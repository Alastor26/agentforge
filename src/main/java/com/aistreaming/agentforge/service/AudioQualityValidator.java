package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.model.ThemeAudioProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Automated FFmpeg/DSP quality curation gate for generated study lofi audio.
 * Normalizes to -16 LUFS, enforces true-peak <= -1.0 dBTP, detects >2.5s dead air,
 * and verifies high-frequency warmth (>6 kHz attenuation).
 */
@Service
public class AudioQualityValidator {

    private static final Logger log = LoggerFactory.getLogger(AudioQualityValidator.class);

    private static final double MAX_TRUE_PEAK_DB = -1.0;
    private static final double MAX_HIGH_FREQ_MEAN_DB = -28.0;
    private static final Pattern EBUR128_I_PATTERN = Pattern.compile("I:\\s*(-?\\d+(?:\\.\\d+)?)\\s*LUFS");
    private static final Pattern EBUR128_PEAK_PATTERN = Pattern.compile("Peak:\\s*(-?\\d+(?:\\.\\d+)?)\\s*dBFS");
    private static final Pattern VOL_MEAN_PATTERN = Pattern.compile("mean_volume:\\s*(-?\\d+(?:\\.\\d+)?)\\s*dB");
    private static final Pattern VOL_MAX_PATTERN = Pattern.compile("max_volume:\\s*(-?\\d+(?:\\.\\d+)?)\\s*dB");
    private static final Pattern SILENCE_DUR_PATTERN = Pattern.compile("silence_duration:\\s*(\\d+(?:\\.\\d+)?)");

    private final MediaToolHealthService toolHealthService;

    public AudioQualityValidator(MediaToolHealthService toolHealthService) {
        this.toolHealthService = toolHealthService;
    }

    /**
     * Applies warmth low-pass filtering and -16 LUFS EBU R128 loudness normalization.
     */
    public boolean normalizeAndShape(Path rawInput, Path outputFile, ThemeAudioProfile profile) {
        return normalizeAndShape(rawInput, outputFile, profile, 0);
    }

    /**
     * Applies warmth low-pass filtering, -16 LUFS EBU R128 loudness normalization,
     * and trims cleanly to {@code targetDurationSeconds} (removing trailing reverb dead-air).
     */
    public boolean normalizeAndShape(Path rawInput, Path outputFile, ThemeAudioProfile profile, int targetDurationSeconds) {
        try {
            if (outputFile.getParent() != null) {
                Files.createDirectories(outputFile.getParent());
            }
        } catch (Exception ex) {
            log.warn("[AudioQA] Could not create output dir: {}", ex.getMessage());
        }

        StringBuilder filterChain = new StringBuilder(String.format(
                "lowpass=f=%d,loudnorm=I=-16:TP=-1.5:LRA=11",
                profile.getLowPassCutoffHz()
        ));
        if (targetDurationSeconds > 2) {
            filterChain.append(String.format(",afade=t=out:st=%.2f:d=0.4", targetDurationSeconds - 0.4));
        }

        List<String> cmd = new ArrayList<>(List.of(
                toolHealthService.getFfmpegPath(), "-y",
                "-i", rawInput.toAbsolutePath().toString()
        ));
        if (targetDurationSeconds > 0) {
            cmd.add("-t");
            cmd.add(String.valueOf(targetDurationSeconds));
        }
        cmd.addAll(List.of(
                "-af", filterChain.toString(),
                "-c:a", "aac",
                "-b:a", "192k",
                "-ar", "44100",
                outputFile.toAbsolutePath().toString()
        ));

        CommandOutput res = runFfmpeg(cmd, 120);
        if (!res.success()) {
            log.error("[AudioQA] Normalization failed for {}: {}", rawInput.getFileName(), res.output());
        }
        return res.success();
    }

    /**
     * Runs loudness/clipping, dead-air silence detection, and >6 kHz harshness checks.
     */
    public ValidationReport validate(Path audioFile) {
        List<String> defects = new ArrayList<>();
        if (audioFile == null || !Files.exists(audioFile)) {
            defects.add("Audio file does not exist: " + audioFile);
            return new ValidationReport(false, -99.0, 0.0, 0.0, true, defects);
        }

        // 1. Loudness & True Peak (ebur128 + volumedetect fallback)
        CommandOutput ebuRes = runFfmpeg(List.of(
                toolHealthService.getFfmpegPath(), "-nostats", "-i", audioFile.toAbsolutePath().toString(),
                "-af", "ebur128=peak=true,volumedetect",
                "-f", "null", "-"
        ), 60);

        double integratedLufs = extractLastDouble(EBUR128_I_PATTERN, ebuRes.output(), -16.0);
        double truePeakDb = extractLastDouble(EBUR128_PEAK_PATTERN, ebuRes.output(),
                extractLastDouble(VOL_MAX_PATTERN, ebuRes.output(), -1.5));

        if (!ebuRes.success()) {
            defects.add("Failed to analyze loudness via FFmpeg.");
        }
        if (truePeakDb > MAX_TRUE_PEAK_DB) {
            defects.add(String.format("True peak %.2f dBTP exceeds %.1f dBTP ceiling (clipping risk).",
                    truePeakDb, MAX_TRUE_PEAK_DB));
        }
        if (integratedLufs < -21.0 || integratedLufs > -12.0) {
            defects.add(String.format("Integrated loudness %.1f LUFS outside target range (-21 to -12 LUFS).",
                    integratedLufs));
        }

        // 2. Dead-Air / Silence Check (>2.5s below -45 dB)
        CommandOutput silenceRes = runFfmpeg(List.of(
                toolHealthService.getFfmpegPath(), "-nostats", "-i", audioFile.toAbsolutePath().toString(),
                "-af", "silencedetect=noise=-45dB:d=2.5",
                "-f", "null", "-"
        ), 60);

        boolean hasSilenceGap = false;
        Matcher silenceMatcher = SILENCE_DUR_PATTERN.matcher(silenceRes.output());
        if (silenceMatcher.find()) {
            hasSilenceGap = true;
            defects.add("Detected silence gap >= 2.5s (" + silenceMatcher.group(1) + "s).");
        }

        // 3. Warmth / Harshness Check (energy above 6 kHz)
        CommandOutput hfRes = runFfmpeg(List.of(
                toolHealthService.getFfmpegPath(), "-nostats", "-i", audioFile.toAbsolutePath().toString(),
                "-af", "highpass=f=6000,volumedetect",
                "-f", "null", "-"
        ), 60);

        double highFreqMeanDb = extractLastDouble(VOL_MEAN_PATTERN, hfRes.output(), -50.0);
        if (highFreqMeanDb > MAX_HIGH_FREQ_MEAN_DB) {
            defects.add(String.format("High-frequency energy (>6 kHz) too harsh: %.1f dB (max %.1f dB).",
                    highFreqMeanDb, MAX_HIGH_FREQ_MEAN_DB));
        }

        boolean approved = defects.isEmpty();
        if (approved) {
            log.info("[AudioQA] APPROVED '{}' | LUFS={} | Peak={} dBTP | >6kHz={} dB",
                    audioFile.getFileName(), integratedLufs, truePeakDb, highFreqMeanDb);
        } else {
            log.warn("[AudioQA] REJECTED '{}': {}", audioFile.getFileName(), defects);
        }

        return new ValidationReport(approved, integratedLufs, truePeakDb, highFreqMeanDb, hasSilenceGap, defects);
    }

    private double extractLastDouble(Pattern pattern, String text, double fallback) {
        Matcher m = pattern.matcher(text);
        double found = fallback;
        while (m.find()) {
            try {
                found = Double.parseDouble(m.group(1));
            } catch (NumberFormatException ignored) {}
        }
        return found;
    }

    private CommandOutput runFfmpeg(List<String> cmd, int timeoutSec) {
        try {
            Process process = new ProcessBuilder(cmd)
                    .redirectErrorStream(true)
                    .start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append("\n");
                }
            }
            boolean finished = process.waitFor(timeoutSec, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return new CommandOutput(false, "Timed out");
            }
            return new CommandOutput(process.exitValue() == 0, sb.toString());
        } catch (Exception ex) {
            return new CommandOutput(false, ex.getMessage());
        }
    }

    private record CommandOutput(boolean success, String output) {}

    public record ValidationReport(
            boolean approved,
            double integratedLufs,
            double truePeakDb,
            double highFreqMeanDb,
            boolean hasSilenceGap,
            List<String> defects
    ) {}
}

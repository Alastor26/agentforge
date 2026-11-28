package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.config.AgentForgeProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * High-performance FFmpeg media processing service.
 * Handles loop generation, audio mixing, timer overlays, and stream assembly.
 */
@Service
public class FfmpegMediaService {

    private static final Logger log = LoggerFactory.getLogger(FfmpegMediaService.class);

    private final MediaToolHealthService toolHealthService;
    private final AgentForgeProperties properties;

    public FfmpegMediaService(MediaToolHealthService toolHealthService, AgentForgeProperties properties) {
        this.toolHealthService = toolHealthService;
        this.properties = properties;
    }

    /**
     * Builds a seamless base looping video from a static artwork or short animation segment.
     */
    public ProcessResult createVideoLoop(
            Path inputVisual,
            Path outputMp4,
            int durationSeconds,
            int width,
            int height,
            int fps
    ) {
        ensureParentDirectory(outputMp4);

        List<String> cmd = new ArrayList<>();
        cmd.add(toolHealthService.getFfmpegPath());
        cmd.add("-y"); // overwrite output
        cmd.add("-loop");
        cmd.add("1");
        cmd.add("-i");
        cmd.add(inputVisual.toAbsolutePath().toString());
        cmd.add("-t");
        cmd.add(String.valueOf(durationSeconds));
        cmd.add("-vf");
        cmd.add(String.format("scale=%d:%d:force_original_aspect_ratio=decrease,pad=%d:%d:(ow-iw)/2:(oh-ih)/2,format=yuv420p",
                width, height, width, height));
        cmd.add("-c:v");
        cmd.add("libx264");
        cmd.add("-r");
        cmd.add(String.valueOf(fps));
        cmd.add("-pix_fmt");
        cmd.add("yuv420p");
        cmd.add(outputMp4.toAbsolutePath().toString());

        log.info("[FfmpegMedia] Rendering base video loop ({}s @ {}x{}): {}", durationSeconds, width, height, outputMp4);
        return executeCommand(cmd, 120);
    }

    /**
     * Mixes music and ambient audio tracks with custom volume weights and loops to target duration.
     */
    public ProcessResult mixAudio(
            Path musicTrack,
            Path ambienceTrack,
            Path outputAudio,
            double musicVolume,
            double ambienceVolume,
            int targetSeconds
    ) {
        ensureParentDirectory(outputAudio);

        List<String> cmd = new ArrayList<>();
        cmd.add(toolHealthService.getFfmpegPath());
        cmd.add("-y");

        boolean hasAmbience = ambienceTrack != null && Files.exists(ambienceTrack);

        cmd.add("-stream_loop");
        cmd.add("-1");
        cmd.add("-i");
        cmd.add(musicTrack.toAbsolutePath().toString());

        if (hasAmbience) {
            cmd.add("-stream_loop");
            cmd.add("-1");
            cmd.add("-i");
            cmd.add(ambienceTrack.toAbsolutePath().toString());
            cmd.add("-filter_complex");
            cmd.add(String.format("[0:a]volume=%.2f[a0];[1:a]volume=%.2f[a1];[a0][a1]amix=inputs=2:duration=first:dropout_transition=2[out]",
                    musicVolume, ambienceVolume));
            cmd.add("-map");
            cmd.add("[out]");
        } else {
            cmd.add("-filter_complex");
            cmd.add(String.format("[0:a]volume=%.2f[out]", musicVolume));
            cmd.add("-map");
            cmd.add("[out]");
        }

        cmd.add("-t");
        cmd.add(String.valueOf(targetSeconds));
        cmd.add("-c:a");
        cmd.add("aac");
        cmd.add("-b:a");
        cmd.add("192k");
        cmd.add(outputAudio.toAbsolutePath().toString());

        log.info("[FfmpegMedia] Mixing audio tracks (duration: {}s) to: {}", targetSeconds, outputAudio);
        return executeCommand(cmd, 180);
    }

    /**
     * Assembles the complete video file with synchronized audio and subtle elapsed study timer overlay.
     */
    public ProcessResult assembleStreamVideo(
            Path videoLoop,
            Path audioTrack,
            Path outputVideo,
            int durationMinutes,
            boolean enableTimer,
            int fps
    ) {
        ensureParentDirectory(outputVideo);
        int totalSeconds = durationMinutes * 60;

        List<String> cmd = new ArrayList<>();
        cmd.add(toolHealthService.getFfmpegPath());
        cmd.add("-y");

        // Loop video input
        cmd.add("-stream_loop");
        cmd.add("-1");
        cmd.add("-i");
        cmd.add(videoLoop.toAbsolutePath().toString());

        // Loop audio input
        cmd.add("-stream_loop");
        cmd.add("-1");
        cmd.add("-i");
        cmd.add(audioTrack.toAbsolutePath().toString());

        // Visual filters (Elapsed study timer in bottom right: hh:mm:ss)
        if (enableTimer) {
            cmd.add("-vf");
            cmd.add("drawtext=text='%{pts\\:gmtime\\:0\\:%H\\\\\\:%M\\\\\\:%S}':" +
                    "x=w-tw-40:y=h-th-30:" +
                    "fontcolor=white@0.65:fontsize=28:box=1:boxcolor=black@0.35:boxborderw=8");
        }

        cmd.add("-t");
        cmd.add(String.valueOf(totalSeconds));
        cmd.add("-c:v");
        cmd.add("libx264");
        cmd.add("-preset");
        cmd.add("veryfast");
        cmd.add("-b:v");
        cmd.add("4500k");
        cmd.add("-g");
        cmd.add(String.valueOf(fps * 2)); // 2s GOP keyframe interval for YouTube Live
        cmd.add("-c:a");
        cmd.add("aac");
        cmd.add("-b:a");
        cmd.add("192k");
        cmd.add("-pix_fmt");
        cmd.add("yuv420p");
        cmd.add(outputVideo.toAbsolutePath().toString());

        log.info("[FfmpegMedia] Assembling full {}m stream video to: {}", durationMinutes, outputVideo);
        return executeCommand(cmd, Math.max(300, durationMinutes * 15));
    }

    /**
     * Probes media metadata using ffprobe.
     */
    public MediaProbeResult probeMedia(Path mediaPath) {
        if (!Files.exists(mediaPath)) {
            return new MediaProbeResult(false, 0, 0, 0, "none", "none", "File not found: " + mediaPath);
        }

        List<String> cmd = List.of(
                toolHealthService.getFfprobePath(),
                "-v", "error",
                "-show_entries", "format=duration:stream=width,height,codec_name,codec_type",
                "-of", "default=noprint_wrappers=1",
                mediaPath.toAbsolutePath().toString()
        );

        ProcessResult result = executeCommand(cmd, 15);
        if (!result.success()) {
            return new MediaProbeResult(false, 0, 0, 0, "none", "none", result.error());
        }

        double duration = 0;
        int width = 0;
        int height = 0;
        String videoCodec = "none";
        String audioCodec = "none";

        for (String line : result.output().split("\r?\n")) {
            line = line.trim();
            if (line.startsWith("duration=")) {
                try {
                    duration = Double.parseDouble(line.substring("duration=".length()));
                } catch (NumberFormatException ignored) {}
            } else if (line.startsWith("width=")) {
                try {
                    width = Integer.parseInt(line.substring("width=".length()));
                } catch (NumberFormatException ignored) {}
            } else if (line.startsWith("height=")) {
                try {
                    height = Integer.parseInt(line.substring("height=".length()));
                } catch (NumberFormatException ignored) {}
            } else if (line.startsWith("codec_name=")) {
                String codec = line.substring("codec_name=".length());
                if ("none".equals(videoCodec)) {
                    videoCodec = codec;
                } else if ("none".equals(audioCodec)) {
                    audioCodec = codec;
                }
            }
        }

        return new MediaProbeResult(true, duration, width, height, videoCodec, audioCodec, null);
    }

    private void ensureParentDirectory(Path filePath) {
        try {
            if (filePath.getParent() != null) {
                Files.createDirectories(filePath.getParent());
            }
        } catch (Exception ex) {
            log.warn("[FfmpegMedia] Failed creating parent directories for {}: {}", filePath, ex.getMessage());
        }
    }

    private ProcessResult executeCommand(List<String> command, int timeoutSeconds) {
        try {
            Process process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start();

            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }

            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return new ProcessResult(false, -1, output.toString(), "Execution timed out after " + timeoutSeconds + "s");
            }

            int exitCode = process.exitValue();
            return new ProcessResult(exitCode == 0, exitCode, output.toString(), exitCode == 0 ? null : "Process exited with code " + exitCode);
        } catch (Exception ex) {
            return new ProcessResult(false, -1, "", ex.getMessage());
        }
    }

    public record ProcessResult(boolean success, int exitCode, String output, String error) {}

    public record MediaProbeResult(
            boolean valid,
            double durationSeconds,
            int width,
            int height,
            String videoCodec,
            String audioCodec,
            String errorMessage
    ) {}
}

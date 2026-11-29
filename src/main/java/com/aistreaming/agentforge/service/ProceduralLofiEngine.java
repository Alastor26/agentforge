package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.config.AgentForgeProperties;
import com.aistreaming.agentforge.model.AudioTrack;
import com.aistreaming.agentforge.model.ThemeAudioProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Pure Java + FFmpeg Procedural Lofi Synthesizer.
 *
 * Generates warm, non-repetitive, YouTube-safe (CC0) study lofi tracks and
 * matching scene ambience stems using jazz chord voicings, Rhodes synthesis,
 * mellow sub-bass, swung boom-bap drums, and shaped pink-noise ambience.
 */
@Service
public class ProceduralLofiEngine {

    private static final Logger log = LoggerFactory.getLogger(ProceduralLofiEngine.class);

    private static final int SAMPLE_RATE = 44100;
    private static final int CHANNELS = 2;

    // 4 distinct 4-chord jazz progressions (MIDI note numbers for 4-note voicings)
    private static final int[][][] PROGRESSIONS = {
            // 0: Fmaj9 -> Dm9 -> Gm9 -> C13 (warm nostalgic)
            {{53, 57, 60, 64, 67}, {50, 53, 57, 60, 64}, {55, 58, 62, 65, 69}, {48, 52, 58, 62, 69}},
            // 1: Ebmaj9 -> Cm9 -> Fm9 -> Bb13 (cozy rainy)
            {{51, 55, 58, 62, 65}, {48, 51, 55, 58, 62}, {53, 56, 60, 63, 67}, {46, 50, 56, 60, 67}},
            // 2: Dmaj9 -> Bm9 -> Em9 -> A13 (uplifting morning)
            {{50, 54, 57, 61, 64}, {47, 50, 54, 57, 61}, {52, 55, 59, 62, 66}, {45, 49, 55, 59, 66}},
            // 3: Cmaj9 -> Am9 -> Dm9 -> G13 (classic lofi)
            {{48, 52, 55, 59, 62}, {45, 48, 52, 55, 59}, {50, 53, 57, 60, 64}, {43, 47, 53, 57, 64}}
    };

    private static final int[] PENTATONIC_OFFSETS = {0, 2, 4, 7, 9, 12, 14};

    private final AgentForgeProperties properties;
    private final AudioQualityValidator qualityValidator;
    private final AudioLibraryService audioLibraryService;
    private final SoundFontLofiService soundFontLofiService;

    public ProceduralLofiEngine(
            AgentForgeProperties properties,
            AudioQualityValidator qualityValidator,
            AudioLibraryService audioLibraryService,
            SoundFontLofiService soundFontLofiService
    ) {
        this.properties = properties;
        this.qualityValidator = qualityValidator;
        this.audioLibraryService = audioLibraryService;
        this.soundFontLofiService = soundFontLofiService;
    }

    /**
     * Batch-generates, normalizes, validates, and registers {@code count} distinct tracks.
     */
    public BatchGenerationResult generateBatch(ThemeAudioProfile theme, int count, int durationSeconds) {
        List<AudioTrack> approvedTracks = new ArrayList<>();
        List<String> rejectedDetails = new ArrayList<>();

        int baseSeed = (int) (System.currentTimeMillis() % 100_000);
        for (int i = 0; i < count; i++) {
            int seed = baseSeed + (i * 37);
            TrackGenerationOutcome outcome = generateAndRegisterTrack(theme, durationSeconds, seed, i + 1);
            if (outcome.approved()) {
                approvedTracks.add(outcome.track());
            } else {
                rejectedDetails.add(outcome.reason());
            }
        }

        // Also ensure matching standalone ambience and character/room foley stems exist
        ensureSceneAmbience(theme, Math.min(durationSeconds, 60));
        ensureStudyFoley(Math.max(72, Math.min(durationSeconds, 72)));

        return new BatchGenerationResult(theme.name(), count, approvedTracks.size(), approvedTracks, rejectedDetails);
    }

    /**
     * Generates one procedural track, normalizes to -16 LUFS, validates via AudioQualityValidator,
     * and persists to SQLite if approved.
     */
    public TrackGenerationOutcome generateAndRegisterTrack(
            ThemeAudioProfile theme,
            int durationSeconds,
            int seed,
            int index
    ) {
        int bpm = theme.pickBpm(seed);
        String slug = theme.name().toLowerCase().replace('_', '-') + "-track-" + seed;
        String relativePath = String.format("assets/audio/lofi-hiphop/%s/%s.m4a",
                theme.getCompatibleSceneList().get(0), slug);

        Path workspace = Paths.get(properties.getWorkspace());
        Path finalOutput = workspace.resolve(relativePath);
        Path tempWav = null;

        try {
            tempWav = Files.createTempFile("agentforge-raw-", ".wav");
            boolean usedSoundFont = soundFontLofiService.isAvailable()
                    && soundFontLofiService.renderLofiMidiToWav(tempWav, theme, bpm, durationSeconds, seed);
            if (!usedSoundFont) {
                synthesizeToWav(tempWav, theme, bpm, durationSeconds, seed, false);
            }

            boolean normalized = qualityValidator.normalizeAndShape(tempWav, finalOutput, theme, durationSeconds);
            if (!normalized) {
                return new TrackGenerationOutcome(false, null, "FFmpeg normalization failed for " + slug);
            }

            AudioQualityValidator.ValidationReport report = qualityValidator.validate(finalOutput);
            if (!report.approved()) {
                Files.deleteIfExists(finalOutput);
                return new TrackGenerationOutcome(false, null,
                        "QA rejected " + slug + ": " + String.join("; ", report.defects()));
            }

            AudioTrack track = new AudioTrack();
            track.setTitle(theme.getDisplayName() + " #" + index + " (" + bpm + " BPM)");
            track.setArtist("AgentForge Procedural Engine");
            track.setAlbum("Home Boy — " + theme.getDisplayName());
            track.setType(AudioTrack.TrackType.MUSIC);
            track.setTheme(theme.name());
            track.setFilePath(relativePath);
            track.setFileSizeBytes(Files.size(finalOutput));
            track.setDurationSeconds(durationSeconds);
            track.setFormat("m4a");
            track.setBitrate(192);
            track.setMood(theme.getMoodTag());
            track.setGenre("lofi-hiphop");
            track.setCompatibleScenes(theme.getCompatibleScenesJson());
            track.setEnergyLevel(theme == ThemeAudioProfile.DEEP_SLEEP_AMBIENT ? "LOW" : "MEDIUM");
            track.setBpm(bpm);
            track.setLicenseType(AudioTrack.LicenseType.SELF_GENERATED_CC0);
            track.setYoutubeMonetizationSafe(true);
            track.setCommercialUseAllowed(true);
            track.setLufs(report.integratedLufs());
            track.setTruePeakDb(report.truePeakDb());
            track.setQaApproved(true);
            track.setIsLoopable(true);

            AudioTrack saved = audioLibraryService.registerTrack(track);
            return new TrackGenerationOutcome(true, saved, null);
        } catch (Exception ex) {
            log.error("[ProceduralLofi] Generation error for {}: {}", slug, ex.getMessage());
            return new TrackGenerationOutcome(false, null, ex.getMessage());
        } finally {
            if (tempWav != null) {
                try { Files.deleteIfExists(tempWav); } catch (IOException ignored) {}
            }
        }
    }

    /**
     * Ensures a standalone scene-matched ambience stem exists in the library.
     */
    public AudioTrack ensureSceneAmbience(ThemeAudioProfile theme, int durationSeconds) {
        String scene = theme.getCompatibleSceneList().get(0);
        String relativePath = String.format("assets/audio/ambience/%s/%s-ambience.m4a",
                scene, theme.getAmbienceType());
        Path workspace = Paths.get(properties.getWorkspace());
        Path finalOutput = workspace.resolve(relativePath);

        if (Files.exists(finalOutput)) {
            List<AudioTrack> existing = audioLibraryService.listAllTracks().stream()
                    .filter(t -> relativePath.equals(t.getFilePath()))
                    .toList();
            if (!existing.isEmpty()) {
                return existing.get(0);
            }
        }

        Path tempWav = null;
        try {
            tempWav = Files.createTempFile("agentforge-amb-", ".wav");
            synthesizeToWav(tempWav, theme, theme.getMinBpm(), durationSeconds, 777, true);
            if (!qualityValidator.normalizeAndShape(tempWav, finalOutput, theme)) {
                return null;
            }
            AudioQualityValidator.ValidationReport report = qualityValidator.validate(finalOutput);
            if (!report.approved()) {
                return null;
            }

            AudioTrack amb = new AudioTrack();
            amb.setTitle(theme.getDisplayName() + " — Scene Ambience");
            amb.setArtist("AgentForge Procedural Engine");
            amb.setType(AudioTrack.TrackType.AMBIENCE);
            amb.setTheme(theme.name());
            amb.setFilePath(relativePath);
            amb.setFileSizeBytes(Files.size(finalOutput));
            amb.setDurationSeconds(durationSeconds);
            amb.setFormat("m4a");
            amb.setBitrate(192);
            amb.setMood(theme.getMoodTag());
            amb.setGenre("ambient");
            amb.setCompatibleScenes(theme.getCompatibleScenesJson());
            amb.setEnergyLevel("LOW");
            amb.setLicenseType(AudioTrack.LicenseType.SELF_GENERATED_CC0);
            amb.setYoutubeMonetizationSafe(true);
            amb.setCommercialUseAllowed(true);
            amb.setLufs(report.integratedLufs());
            amb.setTruePeakDb(report.truePeakDb());
            amb.setQaApproved(true);
            amb.setIsLoopable(true);
            return audioLibraryService.registerTrack(amb);
        } catch (Exception ex) {
            log.warn("[ProceduralLofi] Ambience generation skipped: {}", ex.getMessage());
            return null;
        } finally {
            if (tempWav != null) {
                try { Files.deleteIfExists(tempWav); } catch (IOException ignored) {}
            }
        }
    }

    private static final String FOLEY_TITLE_V2 = "Study Room Foley v2 (Cat, Coffee, Writing, Pages & Yawn)";

    /**
     * Generates a 72-second synchronized study-room foley stem (cat purr, writing scratches,
     * page turns, coffee mug sip/clink, and gentle human yawn/sigh) aligned to the multi-action scene timeline.
     */
    public AudioTrack ensureStudyFoley(int durationSeconds) {
        String relativePath = "assets/audio/foley/study-room-foley.m4a";
        Path workspace = Paths.get(properties.getWorkspace());
        Path finalOutput = workspace.resolve(relativePath);

        if (Files.exists(finalOutput)) {
            List<AudioTrack> existing = audioLibraryService.listAllTracks().stream()
                    .filter(t -> relativePath.equals(t.getFilePath()) && FOLEY_TITLE_V2.equals(t.getTitle()))
                    .toList();
            if (!existing.isEmpty()) {
                return existing.get(0);
            }
        }

        int targetSec = Math.max(durationSeconds, 20);
        Path tempWav = null;
        try {
            tempWav = Files.createTempFile("agentforge-foley-", ".wav");
            synthesizeStudyFoleyToWav(tempWav, targetSec, 909);
            if (!qualityValidator.normalizeAndShape(tempWav, finalOutput, ThemeAudioProfile.RAINY_NIGHT_STUDY, targetSec)) {
                return null;
            }
            AudioQualityValidator.ValidationReport report = qualityValidator.validate(finalOutput);
            if (!report.approved()) {
                return null;
            }

            AudioTrack foley = new AudioTrack();
            foley.setTitle(FOLEY_TITLE_V2);
            foley.setArtist("AgentForge Procedural Engine");
            foley.setType(AudioTrack.TrackType.SOUND_EFFECT);
            foley.setTheme("ALL_SCENES");
            foley.setFilePath(relativePath);
            foley.setFileSizeBytes(Files.size(finalOutput));
            foley.setDurationSeconds(targetSec);
            foley.setFormat("m4a");
            foley.setBitrate(192);
            foley.setMood("cozy-room-realism");
            foley.setGenre("foley");
            foley.setCompatibleScenes("[\"*\"]");
            foley.setEnergyLevel("LOW");
            foley.setLicenseType(AudioTrack.LicenseType.SELF_GENERATED_CC0);
            foley.setYoutubeMonetizationSafe(true);
            foley.setCommercialUseAllowed(true);
            foley.setLufs(report.integratedLufs());
            foley.setTruePeakDb(report.truePeakDb());
            foley.setQaApproved(true);
            foley.setIsLoopable(true);
            return audioLibraryService.registerTrack(foley);
        } catch (Exception ex) {
            log.warn("[ProceduralLofi] Foley generation skipped: {}", ex.getMessage());
            return null;
        } finally {
            if (tempWav != null) {
                try { Files.deleteIfExists(tempWav); } catch (IOException ignored) {}
            }
        }
    }

    private void synthesizeStudyFoleyToWav(Path wavPath, int durationSeconds, int seed) throws IOException {
        int totalSamples = SAMPLE_RATE * durationSeconds;
        Random rng = new Random(seed);
        double penEnv = 0;
        double pageEnv = 0;
        double sipEnv = 0;
        double clinkEnv = 0;
        double clinkT = 0;
        double b0 = 0, b1 = 0, b2 = 0;

        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(wavPath.toFile()), 65536))) {
            writeWavHeader(out, totalSamples);
            for (int n = 0; n < totalSamples; n++) {
                double t = (double) n / SAMPLE_RATE;
                double cycleT = t % 72.0;
                double white = rng.nextDouble() * 2.0 - 1.0;

                // Soft low-passed paper/breath noise (zero harsh white hiss)
                b0 = 0.96 * b0 + white * 0.08;
                b1 = 0.86 * b1 + white * 0.14;
                b2 = 0.992 * b2 + white * 0.03;
                double paperNoise = b1 - b0;

                // 1. Cozy Sleeping Cat Purr (continuous gentle 26/52 Hz rumble, stronger during cat moments)
                double catFocus = ((cycleT >= 12.0 && cycleT < 22.0) || (cycleT >= 60.0 && cycleT < 72.0)) ? 1.55 : 0.75;
                double catBreath = 0.45 + 0.55 * Math.max(0.0, Math.sin(2.0 * Math.PI * 0.28 * t));
                double catPurr = (Math.sin(2.0 * Math.PI * 26.0 * t) * 0.65
                        + Math.sin(2.0 * Math.PI * 52.0 * t) * 0.35) * catBreath * catFocus * 0.22;

                // 2. Pencil Writing Strokes (aligned with writing phases: 0..12s, 30..42s, 52..60s)
                boolean inWritingPhase = (cycleT < 12.0) || (cycleT >= 30.0 && cycleT < 42.0) || (cycleT >= 52.0 && cycleT < 60.0);
                if (inWritingPhase && n % (SAMPLE_RATE / 5) == 0 && rng.nextDouble() < 0.78) {
                    penEnv = 0.45 + rng.nextDouble() * 0.35;
                }
                double penSample = paperNoise * penEnv * 0.62;
                penEnv *= 0.9993;

                // 3. Soft Human Sleepy Yawn & Calm Exhale Sigh (aligned to 23.0..28.0s)
                double yawnSample = 0.0;
                if (cycleT >= 23.0 && cycleT <= 28.0) {
                    double yp = (cycleT - 23.0) / 5.0;
                    double env = Math.sin(Math.PI * yp);
                    env = env * env;
                    double formantHz = 285.0 - 75.0 * yp;
                    double breathVoice = Math.sin(2.0 * Math.PI * formantHz * t) * 0.45
                            + Math.sin(2.0 * Math.PI * (formantHz * 2.0) * t) * 0.12;
                    yawnSample = (breathVoice * 0.35 + b2 * 0.65) * env * 0.42;
                }

                // 4. Notebook Page Turn Rustle (aligned to 45.2..47.4s)
                if (Math.abs(cycleT - 45.2) < (1.0 / SAMPLE_RATE)) {
                    pageEnv = 0.95;
                } else if (Math.abs(cycleT - 46.1) < (1.0 / SAMPLE_RATE)) {
                    pageEnv = 0.75;
                }
                double pageSample = paperNoise * pageEnv * 0.75;
                pageEnv *= 0.99985;

                // 5. Coffee Mug Soft Ceramic Clink + Warm Sip (aligned to 64.5..68.5s)
                if (Math.abs(cycleT - 64.5) < (1.0 / SAMPLE_RATE)) {
                    clinkEnv = 0.90;
                    clinkT = 0.0;
                }
                double clinkSample = (Math.sin(2.0 * Math.PI * 1980.0 * clinkT) * 0.60
                        + Math.sin(2.0 * Math.PI * 3140.0 * clinkT) * 0.40) * clinkEnv * 0.18;
                clinkT += 1.0 / SAMPLE_RATE;
                clinkEnv *= 0.9992;

                if (Math.abs(cycleT - 66.2) < (1.0 / SAMPLE_RATE)) {
                    sipEnv = 0.65;
                }
                double sipSample = (b2 * 0.8 + paperNoise * 0.2) * sipEnv * 0.48;
                sipEnv *= 0.9999;

                double left = catPurr * 0.75 + penSample + yawnSample + pageSample * 0.9 + clinkSample * 0.6 + sipSample;
                double right = catPurr * 1.15 + penSample * 0.85 + yawnSample + pageSample + clinkSample * 0.9 + sipSample;

                left = Math.tanh(left);
                right = Math.tanh(right);
                writeShortLittleEndian(out, (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, left * 32767.0)));
                writeShortLittleEndian(out, (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, right * 32767.0)));
            }
        }
    }

    private void synthesizeToWav(
            Path wavPath,
            ThemeAudioProfile theme,
            int bpm,
            int durationSeconds,
            int seed,
            boolean ambienceOnly
    ) throws IOException {
        int totalSamples = SAMPLE_RATE * durationSeconds;
        int[][] progression = PROGRESSIONS[Math.floorMod(seed, PROGRESSIONS.length)];

        double secondsPerBeat = 60.0 / bpm;
        double samplesPerBeat = secondsPerBeat * SAMPLE_RATE;
        double samplesPerBar = samplesPerBeat * 4.0;
        int rootMidi = progression[0][0];

        Random rng = new Random(seed);
        // Pink noise state (Voss-McCartney 3-pole approximation)
        double b0 = 0, b1 = 0, b2 = 0;

        // Drum & melody trigger state
        int lastStep = -1;
        double kickEnv = 0, kickPhase = 0;
        double snareEnv = 0;
        double hatEnv = 0;
        double melEnv = 0, melFreq = midiToFreq(rootMidi + 12);
        double[] melDelay = new double[(int) (SAMPLE_RATE * 0.375)];
        int melDelayIdx = 0;

        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(wavPath.toFile()), 65536))) {
            writeWavHeader(out, totalSamples);

            for (int n = 0; n < totalSamples; n++) {
                double t = (double) n / SAMPLE_RATE;
                double barPos = (n % (samplesPerBar * 4)) / samplesPerBar; // 0..4 bars
                int chordIdx = Math.min(3, (int) barPos);
                double beatInChord = (n % samplesPerBar) / samplesPerBeat; // 0..4 beats
                int[] chord = progression[chordIdx];

                // Smooth chord envelope (soft attack, gentle sustain)
                double chordEnv = Math.min(1.0, (n % samplesPerBar) / (SAMPLE_RATE * 0.04))
                        * (0.78 + 0.22 * Math.exp(-beatInChord * 0.45));

                // 1. Pink noise (used for ambience-only stems and dusty drum brushes — music tracks stay clean & warm)
                double white = rng.nextDouble() * 2.0 - 1.0;
                b0 = 0.997 * b0 + white * 0.029;
                b1 = 0.985 * b1 + white * 0.032;
                b2 = 0.950 * b2 + white * 0.048;
                double pink = (b0 + b1 + b2) * 0.25;

                double rainLfo = 0.85 + 0.15 * Math.sin(2.0 * Math.PI * 0.05 * t);
                double ambienceSample = ambienceOnly ? (pink * rainLfo * 0.25) : 0.0;

                double left = ambienceSample;
                double right = ambienceSample * 0.96;

                if (!ambienceOnly) {
                    // Subtle analog tape wow/flutter for warm Lofi Girl nostalgia
                    double tapeWow = 1.0 + 0.0016 * Math.sin(2.0 * Math.PI * 0.35 * t);

                    // 2. Warm Felt Rhodes Chords (soft stereo detuned harmonics)
                    double rhodesL = 0;
                    double rhodesR = 0;
                    for (int c = 0; c < chord.length; c++) {
                        double freq = midiToFreq(chord[c]) * tapeWow;
                        double wL = 2.0 * Math.PI * (freq - 0.28) * t;
                        double wR = 2.0 * Math.PI * (freq + 0.28) * t;
                        rhodesL += Math.sin(wL) * 0.72 + Math.sin(2.0 * wL) * 0.12;
                        rhodesR += Math.sin(wR) * 0.72 + Math.sin(2.0 * wR) * 0.12;
                    }
                    double tremolo = 0.93 + 0.07 * Math.sin(2.0 * Math.PI * 2.4 * t);
                    left += (rhodesL / chord.length) * chordEnv * tremolo * 0.44;
                    right += (rhodesR / chord.length) * chordEnv * tremolo * 0.44;

                    // 3. Mellow Sub-Bass
                    double bassFreq = midiToFreq(chord[0] - 12) * tapeWow;
                    double bass = Math.sin(2.0 * Math.PI * bassFreq * t) * chordEnv * 0.26;
                    left += bass;
                    right += bass;

                    // 4. Sequenced step triggers (8th notes with relaxed lofi feel)
                    int currentStep = (int) ((n / samplesPerBeat) * 2.0);
                    if (currentStep != lastStep) {
                        lastStep = currentStep;
                        int stepInBar = currentStep % 8;

                        if (theme.isDrumsEnabled()) {
                            if (stepInBar == 0 || stepInBar == 3 || stepInBar == 5) {
                                kickEnv = 1.0;
                                kickPhase = 0;
                            }
                            if (stepInBar == 2 || stepInBar == 6) {
                                snareEnv = 1.0;
                            }
                            if (stepInBar % 2 == 1) {
                                hatEnv = 0.45;
                            }
                        }

                        // Gentle, sparse dreamy top melody
                        if (rng.nextDouble() < 0.16) {
                            int offset = PENTATONIC_OFFSETS[rng.nextInt(PENTATONIC_OFFSETS.length)];
                            melFreq = midiToFreq(rootMidi + 12 + offset);
                            melEnv = 0.70;
                        }
                    }

                    // Dreamy felt melody + warm room echo
                    double melSample = Math.sin(2.0 * Math.PI * melFreq * tapeWow * t) * melEnv * 0.09;
                    melEnv *= 0.99986;
                    double delayed = melDelay[melDelayIdx];
                    melDelay[melDelayIdx] = melSample + delayed * 0.42;
                    melDelayIdx = (melDelayIdx + 1) % melDelay.length;
                    left += melSample * 0.75 + delayed * 0.50;
                    right += melSample * 0.55 + delayed * 0.65;

                    // 5. Ultra-soft Dusty Percussion (pink-noise brushes, zero harsh white-noise hiss)
                    if (theme.isDrumsEnabled()) {
                        double kFreq = 42.0 + 62.0 * kickEnv;
                        kickPhase += 2.0 * Math.PI * kFreq / SAMPLE_RATE;
                        double kickSample = Math.sin(kickPhase) * kickEnv * 0.26;
                        kickEnv *= 0.9993;

                        double snareSample = (pink * 0.55 + Math.sin(2.0 * Math.PI * 165.0 * t) * 0.45)
                                * snareEnv * 0.10;
                        snareEnv *= 0.9990;

                        double hatSample = pink * hatEnv * 0.03;
                        hatEnv *= 0.9972;

                        left += kickSample + snareSample + hatSample;
                        right += kickSample + snareSample + hatSample;
                    }
                }

                // Soft fade-in / fade-out (0.8s)
                double fade = 1.0;
                int fadeSamples = (int) (SAMPLE_RATE * 0.8);
                if (n < fadeSamples) fade = (double) n / fadeSamples;
                else if (n > totalSamples - fadeSamples) fade = (double) (totalSamples - n) / fadeSamples;

                left = Math.tanh(left * fade * 0.95);
                right = Math.tanh(right * fade * 0.95);

                short sL = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, left * 32767.0));
                short sR = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, right * 32767.0));
                writeShortLittleEndian(out, sL);
                writeShortLittleEndian(out, sR);
            }
        }
    }

    private double midiToFreq(int midiNote) {
        return 440.0 * Math.pow(2.0, (midiNote - 69) / 12.0);
    }

    private void writeWavHeader(DataOutputStream out, int totalSamples) throws IOException {
        int byteRate = SAMPLE_RATE * CHANNELS * 2;
        int dataSize = totalSamples * CHANNELS * 2;
        out.writeBytes("RIFF");
        writeIntLittleEndian(out, 36 + dataSize);
        out.writeBytes("WAVE");
        out.writeBytes("fmt ");
        writeIntLittleEndian(out, 16);
        writeShortLittleEndian(out, (short) 1); // PCM
        writeShortLittleEndian(out, (short) CHANNELS);
        writeIntLittleEndian(out, SAMPLE_RATE);
        writeIntLittleEndian(out, byteRate);
        writeShortLittleEndian(out, (short) (CHANNELS * 2));
        writeShortLittleEndian(out, (short) 16);
        out.writeBytes("data");
        writeIntLittleEndian(out, dataSize);
    }

    private void writeIntLittleEndian(DataOutputStream out, int value) throws IOException {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 24) & 0xFF);
    }

    private void writeShortLittleEndian(DataOutputStream out, short value) throws IOException {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
    }

    public record TrackGenerationOutcome(boolean approved, AudioTrack track, String reason) {}

    public record BatchGenerationResult(
            String theme,
            int requestedCount,
            int approvedCount,
            List<AudioTrack> approvedTracks,
            List<String> rejectedReasons
    ) {}
}

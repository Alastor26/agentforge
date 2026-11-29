package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.config.AgentForgeProperties;
import com.aistreaming.agentforge.model.ThemeAudioProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.sound.midi.*;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * Generates expressive Lofi-Girl-style MIDI arrangements in pure Java
 * and renders them through FluidSynth + a real sampled SoundFont (.sf2)
 * for warm Rhodes, felt piano, acoustic bass, guitar, and jazz brush drums.
 */
@Service
public class SoundFontLofiService {

    private static final Logger log = LoggerFactory.getLogger(SoundFontLofiService.class);

    private static final int PPQ = 480;

    private static final int[][][] CHORD_PROGRESSIONS = {
            // Fmaj9 -> Dm9 -> Gm9 -> C13
            {{53, 57, 60, 64, 67}, {50, 53, 57, 60, 64}, {55, 58, 62, 65, 69}, {48, 52, 58, 62, 69}},
            // Ebmaj9 -> Cm9 -> Fm9 -> Bb13
            {{51, 55, 58, 62, 65}, {48, 51, 55, 58, 62}, {53, 56, 60, 63, 67}, {46, 50, 56, 60, 67}},
            // Dmaj9 -> Bm9 -> Em9 -> A13
            {{50, 54, 57, 61, 64}, {47, 50, 54, 57, 61}, {52, 55, 59, 62, 66}, {45, 49, 55, 59, 66}},
            // Cmaj9 -> Am9 -> Dm9 -> G13
            {{48, 52, 55, 59, 62}, {45, 48, 52, 55, 59}, {50, 53, 57, 60, 64}, {43, 47, 53, 57, 64}}
    };

    private static final int[] PENTATONIC = {0, 2, 4, 7, 9, 12, 14};

    private final AgentForgeProperties properties;

    public SoundFontLofiService(AgentForgeProperties properties) {
        this.properties = properties;
    }

    public boolean isAvailable() {
        return locateFluidSynth() != null && locateSoundFont() != null;
    }

    /**
     * Synthesizes a multi-minute MIDI performance and renders it to WAV via FluidSynth.
     */
    public boolean renderLofiMidiToWav(
            Path outputWav,
            ThemeAudioProfile theme,
            int bpm,
            int durationSeconds,
            int seed
    ) {
        Path fluidSynth = locateFluidSynth();
        Path soundFont = locateSoundFont();
        if (fluidSynth == null || soundFont == null) {
            log.warn("[SoundFontLofi] FluidSynth or .sf2 SoundFont not found.");
            return false;
        }

        Path tempMid = null;
        try {
            tempMid = Files.createTempFile("agentforge-lofi-", ".mid");
            buildMidiSequence(tempMid, theme, bpm, durationSeconds, seed);

            List<String> cmd = List.of(
                    fluidSynth.toAbsolutePath().toString(),
                    "-ni",
                    "-g", "0.75",
                    "-R", "1",      // built-in warm reverb
                    "-C", "1",      // subtle chorus on Rhodes
                    "-F", outputWav.toAbsolutePath().toString(),
                    "-r", "44100",
                    soundFont.toAbsolutePath().toString(),
                    tempMid.toAbsolutePath().toString()
            );

            Process proc = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            StringBuilder out = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    out.append(line).append("\n");
                }
            }
            boolean finished = proc.waitFor(120, TimeUnit.SECONDS);
            if (!finished) {
                proc.destroyForcibly();
                log.error("[SoundFontLofi] FluidSynth timed out.");
                return false;
            }
            if (proc.exitValue() != 0 || !Files.exists(outputWav)) {
                log.error("[SoundFontLofi] FluidSynth failed ({}): {}", proc.exitValue(), out);
                return false;
            }
            log.info("[SoundFontLofi] Rendered SoundFont WAV ({} BPM, {}s) -> {}", bpm, durationSeconds, outputWav.getFileName());
            return true;
        } catch (Exception ex) {
            log.error("[SoundFontLofi] Error rendering MIDI: {}", ex.getMessage());
            return false;
        } finally {
            if (tempMid != null) {
                try { Files.deleteIfExists(tempMid); } catch (Exception ignored) {}
            }
        }
    }

    private void buildMidiSequence(
            Path midPath,
            ThemeAudioProfile theme,
            int bpm,
            int durationSeconds,
            int seed
    ) throws Exception {
        Sequence sequence = new Sequence(Sequence.PPQ, PPQ);
        Track track = sequence.createTrack();

        // Set Tempo
        int mpqn = 60_000_000 / bpm;
        MetaMessage tempoMsg = new MetaMessage();
        tempoMsg.setMessage(0x51, new byte[]{
                (byte) ((mpqn >> 16) & 0xFF),
                (byte) ((mpqn >> 8) & 0xFF),
                (byte) (mpqn & 0xFF)
        }, 3);
        track.add(new MidiEvent(tempoMsg, 0));

        // Instrument assignments (General MIDI)
        // Ch 0: Rhodes Electric Piano (4) or Acoustic Piano (0)
        // Ch 1: Acoustic Upright Bass (32)
        // Ch 2: Nylon Acoustic Guitar (24) / Vibraphone (11)
        // Ch 9: Jazz Brush Drum Kit (Bank 0, Program 40)
        int keysProgram = (theme == ThemeAudioProfile.MORNING_COFFEE_FOCUS) ? 0 : 4;
        int melProgram = (theme == ThemeAudioProfile.LATE_NIGHT_CODING) ? 11 : 24;
        addProgramChange(track, 0, keysProgram, 0);
        addProgramChange(track, 1, 32, 0);
        addProgramChange(track, 2, melProgram, 0);
        addProgramChange(track, 9, 40, 0);

        int[][] progression = CHORD_PROGRESSIONS[Math.floorMod(seed, CHORD_PROGRESSIONS.length)];
        int rootMidi = progression[0][0];
        Random rng = new Random(seed);

        double totalBeats = (durationSeconds * bpm) / 60.0;
        // Add +1 bar padding so FluidSynth never decays into trailing silence before target durationSeconds
        int totalBars = Math.max(4, (int) Math.ceil(totalBeats / 4.0) + 1);
        long barTicks = PPQ * 4L;

        for (int bar = 0; bar < totalBars; bar++) {
            long barStart = bar * barTicks;
            int[] chord = progression[bar % progression.length];

            // 1. Humanized rolled Rhodes / Piano chord
            for (int i = 0; i < chord.length; i++) {
                long strumTick = barStart + (i * 18L) + rng.nextInt(8);
                int vel = 56 + rng.nextInt(14);
                addNote(track, 0, chord[i], vel, strumTick, barTicks - 60);
            }

            // 2. Warm Upright / Fingered Bass (root + gentle 5th pickup)
            int bassNote = chord[0] - 12;
            addNote(track, 1, bassNote, 60 + rng.nextInt(8), barStart, PPQ * 3L - 30);
            addNote(track, 1, bassNote + 7, 48 + rng.nextInt(8), barStart + PPQ * 3L, PPQ - 30);

            // 3. Sparse, gentle top melody (2-3 notes per bar, lots of breathing room)
            for (int beat = 0; beat < 4; beat++) {
                if (rng.nextDouble() < 0.42) {
                    int note = rootMidi + 12 + PENTATONIC[rng.nextInt(PENTATONIC.length)];
                    long tick = barStart + (beat * PPQ) + (rng.nextBoolean() ? 0 : PPQ / 2L);
                    int vel = 44 + rng.nextInt(14);
                    addNote(track, 2, note, vel, tick, PPQ + PPQ / 2L);
                }
            }

            // 4. Soft Jazz Brush Drums with subtle lofi swing
            if (theme.isDrumsEnabled()) {
                addNote(track, 9, 36, 58, barStart, PPQ / 2L);                        // Beat 1 Kick
                addNote(track, 9, 36, 52, barStart + (long) (PPQ * 1.5), PPQ / 2L);   // Syncopated Kick
                addNote(track, 9, 38, 46, barStart + PPQ + 12, PPQ / 2L);             // Beat 2 Brush Snare
                addNote(track, 9, 36, 54, barStart + (PPQ * 2L), PPQ / 2L);           // Beat 3 Kick
                addNote(track, 9, 38, 48, barStart + (PPQ * 3L) + 14, PPQ / 2L);      // Beat 4 Brush Snare

                for (int eighth = 0; eighth < 8; eighth++) {
                    long swingOffset = (eighth % 2 == 1) ? 34L : 0L;
                    long hatTick = barStart + (eighth * (PPQ / 2L)) + swingOffset;
                    int hatVel = (eighth % 2 == 0) ? 34 + rng.nextInt(6) : 24 + rng.nextInt(6);
                    addNote(track, 9, 42, hatVel, hatTick, PPQ / 4L);
                }
            }
        }

        MidiSystem.write(sequence, 1, midPath.toFile());
    }

    private void addProgramChange(Track track, int channel, int program, long tick) throws InvalidMidiDataException {
        ShortMessage sm = new ShortMessage();
        sm.setMessage(ShortMessage.PROGRAM_CHANGE, channel, program, 0);
        track.add(new MidiEvent(sm, tick));
    }

    private void addNote(Track track, int channel, int pitch, int velocity, long startTick, long durationTicks)
            throws InvalidMidiDataException {
        ShortMessage on = new ShortMessage();
        on.setMessage(ShortMessage.NOTE_ON, channel, pitch, Math.max(1, Math.min(127, velocity)));
        track.add(new MidiEvent(on, startTick));

        ShortMessage off = new ShortMessage();
        off.setMessage(ShortMessage.NOTE_OFF, channel, pitch, 0);
        track.add(new MidiEvent(off, startTick + Math.max(60, durationTicks)));
    }

    private Path locateFluidSynth() {
        Path toolsExe = Paths.get(System.getProperty("user.home"), "tools", "fluidsynth", "bin", "fluidsynth.exe");
        if (Files.isExecutable(toolsExe)) return toolsExe;
        try (var stream = Files.walk(Paths.get(System.getProperty("user.home"), "tools", "fluidsynth"), 3)) {
            return stream.filter(p -> p.getFileName().toString().equalsIgnoreCase("fluidsynth.exe"))
                    .findFirst().orElse(null);
        } catch (Exception ignored) {
            return null;
        }
    }

    private Path locateSoundFont() {
        Path sf = Paths.get(properties.getAssetsDir() != null
                ? properties.getAssetsDir()
                : "assets", "audio", "soundfonts", "FluidR3_GM.sf2");
        if (Files.exists(sf)) return sf;
        Path fallback = Paths.get("assets/audio/soundfonts/FluidR3_GM.sf2");
        return Files.exists(fallback) ? fallback : null;
    }
}

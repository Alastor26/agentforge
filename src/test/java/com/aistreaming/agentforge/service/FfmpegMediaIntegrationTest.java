package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.config.AgentForgeProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class FfmpegMediaIntegrationTest {

    @TempDir
    Path tempDir;

    @Test
    void rendersVideoLoopMixesAudioAndAssemblesWithTimerAndSync() throws Exception {
        MediaToolHealthService healthService = new MediaToolHealthService();
        assertTrue(healthService.checkFfmpeg().available(), "FFmpeg must be available");
        assertTrue(healthService.checkFfprobe().available(), "FFprobe must be available");

        AgentForgeProperties props = new AgentForgeProperties();
        FfmpegMediaService mediaService = new FfmpegMediaService(healthService, props);

        Path refImage = Paths.get("assets/characters/reference_main_character.jpg");
        assertTrue(Files.exists(refImage), "Reference character image must exist");

        // Generate 2s synthetic sine audio input via FFmpeg lavfi
        Path rawMusic = tempDir.resolve("music.wav");
        Process audioGen = new ProcessBuilder(
                List.of(
                        healthService.getFfmpegPath(), "-y",
                        "-f", "lavfi", "-i", "sine=frequency=440:duration=2",
                        rawMusic.toAbsolutePath().toString()
                )
        ).redirectErrorStream(true).start();
        assertTrue(audioGen.waitFor(15, TimeUnit.SECONDS));
        assertEquals(0, audioGen.exitValue());

        Path loopMp4 = tempDir.resolve("loop.mp4");
        FfmpegMediaService.ProcessResult loopResult = mediaService.createVideoLoop(
                refImage, loopMp4, 2, 640, 360, 30
        );
        assertTrue(loopResult.success(), "createVideoLoop failed: " + loopResult.output());
        assertTrue(Files.exists(loopMp4));

        Path mixedAudio = tempDir.resolve("mixed.m4a");
        FfmpegMediaService.ProcessResult mixResult = mediaService.mixAudio(
                rawMusic, null, mixedAudio, 0.70, 0.30, 2
        );
        assertTrue(mixResult.success(), "mixAudio failed: " + mixResult.output());
        assertTrue(Files.exists(mixedAudio));

        Path finalMp4 = tempDir.resolve("final_with_timer.mp4");
        FfmpegMediaService.ProcessResult assembleResult = mediaService.assembleStreamVideoSeconds(
                loopMp4, mixedAudio, finalMp4, 3, true, 30
        );
        assertTrue(assembleResult.success(), "assembleStreamVideoSeconds failed: " + assembleResult.output());
        assertTrue(Files.exists(finalMp4));

        FfmpegMediaService.MediaProbeResult probe = mediaService.probeMedia(finalMp4);
        assertTrue(probe.valid(), "probeMedia failed: " + probe.errorMessage());
        assertEquals(640, probe.width());
        assertEquals(360, probe.height());
        assertEquals("h264", probe.videoCodec());
        assertEquals("aac", probe.audioCodec());
        assertTrue(Math.abs(probe.durationSeconds() - 3.0) <= 0.5,
                "Expected ~3.0s duration, got " + probe.durationSeconds());
    }
}

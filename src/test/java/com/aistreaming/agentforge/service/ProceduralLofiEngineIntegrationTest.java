package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.model.AudioTrack;
import com.aistreaming.agentforge.model.ThemeAudioProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:file:lofi_engine_test?mode=memory&cache=shared",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ProceduralLofiEngineIntegrationTest {

    @TempDir
    static Path testWorkspace;

    @DynamicPropertySource
    static void overridePaths(DynamicPropertyRegistry registry) {
        String ws = testWorkspace.toAbsolutePath().toString().replace("\\", "/");
        registry.add("agentforge.workspace", () -> ws);
        registry.add("agentforge.output-dir", () -> ws + "/output");
        registry.add("agentforge.assets-dir", () -> ws + "/assets");
    }

    @Autowired
    private ProceduralLofiEngine lofiEngine;

    @Autowired
    private AudioQualityValidator audioValidator;

    @Autowired
    private AudioLibraryService audioLibraryService;

    @Autowired
    private FfmpegMediaService ffmpegMediaService;

    @TempDir
    Path tempDir;

    @Test
    void generatesValidatesCrossfadesAndRegistersLofiTracks() {
        ProceduralLofiEngine.BatchGenerationResult batch =
                lofiEngine.generateBatch(ThemeAudioProfile.RAINY_NIGHT_STUDY, 2, 10);

        assertEquals(2, batch.requestedCount());
        assertEquals(2, batch.approvedCount(), "Rejected reasons: " + batch.rejectedReasons());
        assertEquals(2, batch.approvedTracks().size());

        for (AudioTrack track : batch.approvedTracks()) {
            assertEquals(AudioTrack.LicenseType.SELF_GENERATED_CC0, track.getLicenseType());
            assertTrue(Boolean.TRUE.equals(track.getYoutubeMonetizationSafe()));
            assertTrue(Boolean.TRUE.equals(track.getQaApproved()));
            assertTrue(audioLibraryService.isYouTubeSafe(track));
            assertNotNull(track.getLufs());
            assertTrue(track.getTruePeakDb() <= -1.0, "True peak exceeded -1.0 dBTP: " + track.getTruePeakDb());
        }

        // Verify crossfade stitching + ambience layering works cleanly
        Path t1 = testWorkspace.resolve(batch.approvedTracks().get(0).getFilePath());
        Path t2 = testWorkspace.resolve(batch.approvedTracks().get(1).getFilePath());
        Path stitchedOut = tempDir.resolve("stitched.m4a");
        FfmpegMediaService.ProcessResult stitchRes = ffmpegMediaService.stitchAndMixAudio(
                List.of(t1, t2), null, stitchedOut, 0.70, 0.30, 15
        );
        assertTrue(stitchRes.success(), "Crossfade stitch failed: " + stitchRes.output());
        assertTrue(Files.exists(stitchedOut));

        AudioQualityValidator.ValidationReport stitchedReport = audioValidator.validate(stitchedOut);
        assertTrue(stitchedReport.approved(), "Stitched audio failed QA: " + stitchedReport.defects());
    }
}

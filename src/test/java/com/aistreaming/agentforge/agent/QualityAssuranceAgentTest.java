package com.aistreaming.agentforge.agent;

import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.service.FfmpegMediaService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QualityAssuranceAgentTest {

    @TempDir
    Path tempDir;

    @Test
    void flagsNonExistentFile() {
        FfmpegMediaService mediaService = mock(FfmpegMediaService.class);
        QualityAssuranceAgent qaAgent = new QualityAssuranceAgent(mediaService);

        StreamSession session = new StreamSession();
        QualityAssuranceAgent.QaReport report = qaAgent.validateOutput(tempDir.resolve("missing.mp4"), session);

        assertFalse(report.passed());
        assertTrue(report.defects().get(0).contains("does not exist"));
    }

    @Test
    void validatesValidMediaSuccessfully() throws IOException {
        Path dummyFile = tempDir.resolve("valid_stream.mp4");
        Files.writeString(dummyFile, "dummy video data content");

        FfmpegMediaService mediaService = mock(FfmpegMediaService.class);
        when(mediaService.probeMedia(any(Path.class))).thenReturn(
                new FfmpegMediaService.MediaProbeResult(true, 7200.0, 1920, 1080, "h264", "aac", null)
        );

        QualityAssuranceAgent qaAgent = new QualityAssuranceAgent(mediaService);
        StreamSession session = new StreamSession();
        session.setDurationMinutes(120);
        session.setResolutionWidth(1920);
        session.setResolutionHeight(1080);

        QualityAssuranceAgent.QaReport report = qaAgent.validateOutput(dummyFile, session);

        assertTrue(report.passed());
        assertTrue(report.defects().isEmpty());
    }

    @Test
    void reportsDurationAndCodecDefects() throws IOException {
        Path dummyFile = tempDir.resolve("bad_stream.mp4");
        Files.writeString(dummyFile, "dummy video data content");

        FfmpegMediaService mediaService = mock(FfmpegMediaService.class);
        when(mediaService.probeMedia(any(Path.class))).thenReturn(
                new FfmpegMediaService.MediaProbeResult(true, 3600.0, 1280, 720, "vp9", "mp3", null)
        );

        QualityAssuranceAgent qaAgent = new QualityAssuranceAgent(mediaService);
        StreamSession session = new StreamSession();
        session.setDurationMinutes(120); // expects 7200s
        session.setResolutionWidth(1920);
        session.setResolutionHeight(1080);

        QualityAssuranceAgent.QaReport report = qaAgent.validateOutput(dummyFile, session);

        assertFalse(report.passed());
        assertEquals(4, report.defects().size());
        assertTrue(report.defects().stream().anyMatch(d -> d.contains("Duration mismatch")));
        assertTrue(report.defects().stream().anyMatch(d -> d.contains("Resolution mismatch")));
        assertTrue(report.defects().stream().anyMatch(d -> d.contains("H.264")));
        assertTrue(report.defects().stream().anyMatch(d -> d.contains("AAC")));
    }
}

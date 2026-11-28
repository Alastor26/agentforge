package com.aistreaming.agentforge.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaToolHealthServiceTest {

    private final MediaToolHealthService service = new MediaToolHealthService();

    @Test
    void resolvesFfmpegAndFfprobeBinaries() {
        assertNotNull(service.getFfmpegPath());
        assertNotNull(service.getFfprobePath());

        MediaToolHealthService.ToolStatus ffmpeg = service.checkFfmpeg();
        assertTrue(ffmpeg.available(), "FFmpeg should be available and executable: " + ffmpeg.detail());
        assertTrue(ffmpeg.detail().toLowerCase().contains("ffmpeg version"), "Version string should identify FFmpeg");

        MediaToolHealthService.ToolStatus ffprobe = service.checkFfprobe();
        assertTrue(ffprobe.available(), "FFprobe should be available and executable: " + ffprobe.detail());
        assertTrue(ffprobe.detail().toLowerCase().contains("ffprobe version"), "Version string should identify FFprobe");
    }
}

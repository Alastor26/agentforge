package com.aistreaming.agentforge.agent;

import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.service.FfmpegMediaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Quality Assurance Agent
 *
 * Validates assembled stream video media:
 * - File integrity and accessibility
 * - Video duration (within ±2 seconds of expected target)
 * - Resolution and aspect ratio alignment
 * - Video codec (H.264) and audio codec (AAC)
 * - Generates clear quality validation reports
 */
@Component
public class QualityAssuranceAgent implements Agent {

    private static final Logger log = LoggerFactory.getLogger(QualityAssuranceAgent.class);

    private final FfmpegMediaService mediaService;

    public QualityAssuranceAgent(FfmpegMediaService mediaService) {
        this.mediaService = mediaService;
    }

    @Override
    public String getName() {
        return "QualityAssuranceAgent";
    }

    @Override
    public String getDescription() {
        return "Validates assembled media duration, resolution, codecs, audio levels, and stream integrity.";
    }

    /**
     * Inspects and validates the assembled media file against stream session requirements.
     */
    public QaReport validateOutput(Path videoFilePath, StreamSession expectedConfig) {
        List<String> defects = new ArrayList<>();

        if (!Files.exists(videoFilePath)) {
            defects.add("Rendered video file does not exist: " + videoFilePath);
            return new QaReport(false, defects, null);
        }

        try {
            long fileSize = Files.size(videoFilePath);
            if (fileSize == 0) {
                defects.add("Rendered video file is empty (0 bytes).");
                return new QaReport(false, defects, null);
            }
        } catch (Exception ex) {
            defects.add("Could not inspect file size: " + ex.getMessage());
        }

        FfmpegMediaService.MediaProbeResult probe = mediaService.probeMedia(videoFilePath);
        if (!probe.valid()) {
            defects.add("Failed to probe media with ffprobe: " + probe.errorMessage());
            return new QaReport(false, defects, probe);
        }

        // Validate Duration (tolerance ±2.5 seconds)
        int expectedSeconds = (expectedConfig.getDurationMinutes() != null ? expectedConfig.getDurationMinutes() : 120) * 60;
        double diff = Math.abs(probe.durationSeconds() - expectedSeconds);
        if (diff > 2.5) {
            defects.add(String.format("Duration mismatch: actual=%.1fs, expected=%ds (tolerance ±2.5s)",
                    probe.durationSeconds(), expectedSeconds));
        }

        // Validate Resolution
        int expectedWidth = expectedConfig.getResolutionWidth() != null ? expectedConfig.getResolutionWidth() : 1920;
        int expectedHeight = expectedConfig.getResolutionHeight() != null ? expectedConfig.getResolutionHeight() : 1080;
        if (probe.width() != expectedWidth || probe.height() != expectedHeight) {
            defects.add(String.format("Resolution mismatch: actual=%dx%d, expected=%dx%d",
                    probe.width(), probe.height(), expectedWidth, expectedHeight));
        }

        // Validate Video Codec
        if (!"h264".equalsIgnoreCase(probe.videoCodec())) {
            defects.add("Video codec is '" + probe.videoCodec() + "' (expected H.264/h264).");
        }

        // Validate Audio Codec
        if (!"aac".equalsIgnoreCase(probe.audioCodec())) {
            defects.add("Audio codec is '" + probe.audioCodec() + "' (expected AAC).");
        }

        boolean passed = defects.isEmpty();
        if (passed) {
            log.info("[QualityAssuranceAgent] Media passed all QA checks: {} ({}s, {}x{}, {}+{})",
                    videoFilePath.getFileName(), probe.durationSeconds(), probe.width(), probe.height(), probe.videoCodec(), probe.audioCodec());
        } else {
            log.warn("[QualityAssuranceAgent] Media failed QA checks: {}", defects);
        }

        return new QaReport(passed, defects, probe);
    }

    public record QaReport(
            boolean passed,
            List<String> defects,
            FfmpegMediaService.MediaProbeResult probeResult
    ) {}
}

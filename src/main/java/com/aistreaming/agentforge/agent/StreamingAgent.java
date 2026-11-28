package com.aistreaming.agentforge.agent;

import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.service.MediaToolHealthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Streaming Agent
 *
 * Prepares YouTube RTMP / OBS broadcast configuration, checks pre-flight readiness,
 * and builds sanitized FFmpeg RTMP push commands without ever logging or storing stream keys.
 */
@Component
public class StreamingAgent implements Agent {

    private static final Logger log = LoggerFactory.getLogger(StreamingAgent.class);
    private static final String YOUTUBE_RTMP_INGEST = "rtmp://a.rtmp.youtube.com/live2";

    private final MediaToolHealthService mediaToolHealthService;

    public StreamingAgent(MediaToolHealthService mediaToolHealthService) {
        this.mediaToolHealthService = mediaToolHealthService;
    }

    @Override
    public String getName() {
        return "StreamingAgent";
    }

    @Override
    public String getDescription() {
        return "Validates broadcast readiness, prepares RTMP/OBS settings, and enforces approval gates before going live.";
    }

    /**
     * Checks whether all technical prerequisites for YouTube RTMP broadcasting are satisfied.
     * Never reads or exposes the actual stream key value — only checks if {@code YOUTUBE_STREAM_KEY} is set.
     */
    public BroadcastReadiness checkReadiness(StreamSession stream, Path assembledVideoPath, boolean userApproved) {
        List<String> blockers = new ArrayList<>();

        if (!mediaToolHealthService.checkFfmpeg().available()) {
            blockers.add("FFmpeg is not available.");
        }
        if (assembledVideoPath == null || !Files.exists(assembledVideoPath)) {
            blockers.add("Assembled stream MP4 does not exist yet.");
        }
        if (!userApproved) {
            blockers.add("Explicit user approval is required before going live.");
        }

        String envKey = System.getenv("YOUTUBE_STREAM_KEY");
        if (envKey == null || envKey.isBlank()) {
            blockers.add("YOUTUBE_STREAM_KEY environment variable is not set (or use OBS Studio manually).");
        }

        boolean ready = blockers.isEmpty();
        log.info("[StreamingAgent] Broadcast readiness for '{}': ready={}, blockers={}",
                stream.getName(), ready, blockers.size());

        return new BroadcastReadiness(
                ready,
                YOUTUBE_RTMP_INGEST,
                stream.getVideoBitrateKbps() != null ? stream.getVideoBitrateKbps() : 4500,
                stream.getAudioBitrateKbps() != null ? stream.getAudioBitrateKbps() : 192,
                stream.getKeyframeIntervalSec() != null ? stream.getKeyframeIntervalSec() : 2,
                blockers
        );
    }

    /**
     * Returns a sanitized FFmpeg RTMP command preview (with {@code <YOUTUBE_STREAM_KEY>} placeholder).
     */
    public String buildSanitizedRtmpCommand(Path videoFile, StreamSession stream) {
        int bitrate = stream.getVideoBitrateKbps() != null ? stream.getVideoBitrateKbps() : 4500;
        int audioBitrate = stream.getAudioBitrateKbps() != null ? stream.getAudioBitrateKbps() : 192;
        return String.format(
                "ffmpeg -re -i \"%s\" -c:v copy -c:a copy -b:v %dk -b:a %dk -f flv \"%s/$YOUTUBE_STREAM_KEY\"",
                videoFile.toAbsolutePath(), bitrate, audioBitrate, YOUTUBE_RTMP_INGEST
        );
    }

    public record BroadcastReadiness(
            boolean readyToBroadcast,
            String ingestUrl,
            int videoBitrateKbps,
            int audioBitrateKbps,
            int keyframeIntervalSec,
            List<String> blockers
    ) {}
}

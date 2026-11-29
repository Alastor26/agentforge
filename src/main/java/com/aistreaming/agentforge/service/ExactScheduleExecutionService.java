package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.agent.StreamingAgent;
import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.pipeline.ProductionPipelineService;
import com.aistreaming.agentforge.repository.StreamSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Exact-Time Scheduled Execution Engine.
 *
 * Monitors streams locked to an explicit user-requested target timestamp and triggers
 * pre-production or exact-time LIVE / PREMIERE / UPLOAD execution strictly at the requested time.
 */
@Service
public class ExactScheduleExecutionService {

    private static final Logger log = LoggerFactory.getLogger(ExactScheduleExecutionService.class);

    private final StreamSessionRepository streamRepository;
    private final ProductionPipelineService pipelineService;
    private final StreamingAgent streamingAgent;

    public ExactScheduleExecutionService(
            StreamSessionRepository streamRepository,
            ProductionPipelineService pipelineService,
            StreamingAgent streamingAgent
    ) {
        this.streamRepository = streamRepository;
        this.pipelineService = pipelineService;
        this.streamingAgent = streamingAgent;
    }

    @Scheduled(fixedDelay = 5000)
    public void tickScheduledStreams() {
        LocalDateTime now = LocalDateTime.now();
        List<StreamSession> scheduled = streamRepository.findByStatus(StreamSession.ProductionStatus.SCHEDULED);
        for (StreamSession stream : scheduled) {
            if (!Boolean.TRUE.equals(stream.getExactTimeLock())
                    || stream.getScheduledStart() == null
                    || stream.getTriggeredAt() != null) {
                continue;
            }
            if (!now.isBefore(stream.getScheduledStart())) {
                executeAtExactTime(stream, now);
            }
        }
    }

    /**
     * Triggers broadcast / premiere / upload readiness strictly when {@code scheduledStart} arrives.
     */
    public synchronized StreamSession executeAtExactTime(StreamSession stream, LocalDateTime executionTime) {
        if (stream.getTriggeredAt() != null) {
            return stream;
        }
        stream.setTriggeredAt(executionTime);

        Path videoPath = stream.getAssembledVideoPath() != null
                ? Paths.get(stream.getAssembledVideoPath())
                : null;

        if (stream.getPublishMode() == StreamSession.PublishMode.LIVE) {
            StreamingAgent.BroadcastReadiness readiness = pipelineService.checkBroadcastReadiness(stream.getId());
            if (!readiness.readyToBroadcast()) {
                log.warn("[ExactScheduler] Stream {} due at {} CANNOT go LIVE yet — blockers: {}",
                        stream.getId(), executionTime, readiness.blockers());
                stream.setStatus(StreamSession.ProductionStatus.FAILED);
                return streamRepository.save(stream);
            }
            String sanitizedCmd = videoPath != null ? streamingAgent.buildSanitizedRtmpCommand(videoPath, stream) : "";
            log.info("[ExactScheduler] EXACT-TIME LIVE TRIGGER for stream {} at {} | Command: {}",
                    stream.getId(), executionTime, sanitizedCmd);
            stream.setStatus(StreamSession.ProductionStatus.LIVE);
            return streamRepository.save(stream);
        }

        boolean videoExists = videoPath != null && Files.exists(videoPath);
        log.info("[ExactScheduler] EXACT-TIME {} TRIGGER for stream {} at {} | VideoReady={} | Metadata={}",
                stream.getPublishMode(), stream.getId(), executionTime, videoExists, stream.getMetadataBundlePath());
        stream.setStatus(videoExists ? StreamSession.ProductionStatus.COMPLETED : StreamSession.ProductionStatus.FAILED);
        return streamRepository.save(stream);
    }
}

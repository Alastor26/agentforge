package com.aistreaming.agentforge.pipeline;

import com.aistreaming.agentforge.model.PipelineStage;
import com.aistreaming.agentforge.model.StreamSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Supervisor / Orchestrator
 *
 * The central coordinator for the production pipeline.
 * Manages stage transitions, agent handoffs, and failure recovery.
 */
@Component
public class ProductionSupervisor {

    private static final Logger log = LoggerFactory.getLogger(ProductionSupervisor.class);

    private static final int MAX_RETRIES = 3;

    /**
     * Advance the pipeline to the next appropriate stage.
     * Idempotent — safe to call after a resume.
     */
    public void advance(StreamSession stream, PipelineStage currentStage) {
        log.info("[Supervisor] Stream '{}' — advancing from stage {}",
                stream.getName(), currentStage.getStageName());

        if (currentStage.getRetryCount() >= MAX_RETRIES) {
            failStage(currentStage, "Max retries (" + MAX_RETRIES + ") exceeded.");
            return;
        }

        currentStage.setStatus(StreamSession.ProductionStatus.IN_PROGRESS);
        currentStage.setStartedAt(LocalDateTime.now());

        log.info("[Supervisor] Stage {} — IN_PROGRESS", currentStage.getStageName());
    }

    /**
     * Mark a stage as completed and log the transition.
     */
    public void completeStage(PipelineStage stage) {
        stage.setStatus(StreamSession.ProductionStatus.COMPLETED);
        stage.setCompletedAt(LocalDateTime.now());
        log.info("[Supervisor] Stage {} — COMPLETED", stage.getStageName());
    }

    /**
     * Mark a stage as failed with a reason.
     */
    public void failStage(PipelineStage stage, String reason) {
        stage.setStatus(StreamSession.ProductionStatus.FAILED);
        stage.setErrorMessage(reason);
        stage.setCompletedAt(LocalDateTime.now());
        log.error("[Supervisor] Stage {} — FAILED: {}", stage.getStageName(), reason);
    }

    /**
     * Increment retry count and reset status to IN_PROGRESS.
     */
    public void retryStage(PipelineStage stage) {
        stage.setRetryCount(stage.getRetryCount() + 1);
        stage.setStatus(StreamSession.ProductionStatus.IN_PROGRESS);
        stage.setErrorMessage(null);
        log.warn("[Supervisor] Stage {} — RETRY attempt {}",
                stage.getStageName(), stage.getRetryCount());
    }

    /**
     * Request a stage to pause and wait for user input.
     */
    public void requestApproval(PipelineStage stage, String message) {
        stage.setStatus(StreamSession.ProductionStatus.AWAITING_APPROVAL);
        stage.setNotes(message);
        log.info("[Supervisor] Stage {} — AWAITING_APPROVAL: {}", stage.getStageName(), message);
    }
}

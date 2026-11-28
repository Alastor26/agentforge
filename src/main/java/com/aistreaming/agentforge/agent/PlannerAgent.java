package com.aistreaming.agentforge.agent;

import com.aistreaming.agentforge.model.StreamSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Planner Agent
 *
 * Converts a stream session's requirements into a structured production plan.
 * Identifies missing information, resolves dependencies, and orders tasks.
 */
@Component
public class PlannerAgent implements Agent {

    private static final Logger log = LoggerFactory.getLogger(PlannerAgent.class);

    @Override
    public String getName() {
        return "PlannerAgent";
    }

    @Override
    public String getDescription() {
        return "Converts stream requirements into a structured, ordered production plan.";
    }

    /**
     * Validates that a stream session has enough information to plan.
     * Returns a human-readable summary of what is missing.
     */
    public ValidationResult validate(StreamSession stream) {
        StringBuilder missing = new StringBuilder();

        if (stream.getName() == null || stream.getName().isBlank()) {
            missing.append("- Stream name is required.\n");
        }
        if (stream.getTargetPlatform() == null || stream.getTargetPlatform().isBlank()) {
            missing.append("- Target platform is required.\n");
        }
        if (stream.getDurationMinutes() == null || stream.getDurationMinutes() <= 0) {
            missing.append("- Stream duration is required.\n");
        }
        if (stream.getResolutionWidth() == null || stream.getResolutionHeight() == null) {
            missing.append("- Output resolution is required.\n");
        }
        if (stream.getFrameRate() == null) {
            missing.append("- Frame rate is required.\n");
        }

        boolean valid = missing.isEmpty();
        if (!valid) {
            log.warn("[PlannerAgent] Validation failed for stream '{}':\n{}", stream.getName(), missing);
        } else {
            log.info("[PlannerAgent] Stream '{}' passed validation — ready to plan.", stream.getName());
        }

        return new ValidationResult(valid, missing.toString().trim());
    }

    public record ValidationResult(boolean valid, String missingFields) {}
}

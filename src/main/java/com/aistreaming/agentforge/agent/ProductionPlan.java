package com.aistreaming.agentforge.agent;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Structured output produced by {@link PlannerAgent} for a {@code StreamSession}.
 * Captures the selected time-aware scene, ordered production tasks, resource gaps,
 * scheduling assessment, and risks before asset/media stages begin.
 */
public record ProductionPlan(
        Long streamId,
        String streamName,
        String selectedSceneProfileId,
        String sceneDisplayName,
        LocalDateTime recommendedStartTime,
        String scheduleRating,
        String generatedTitle,
        List<String> hashtags,
        int durationMinutes,
        int availableAudioMinutes,
        int missingAudioMinutes,
        List<String> orderedTasks,
        List<String> risks
) {}

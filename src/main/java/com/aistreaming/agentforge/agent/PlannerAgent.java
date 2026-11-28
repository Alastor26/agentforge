package com.aistreaming.agentforge.agent;

import com.aistreaming.agentforge.model.SceneProfile;
import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.service.StreamScheduler;
import com.aistreaming.agentforge.service.StreamTitleGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Planner Agent
 *
 * Converts a stream session's requirements into a structured production plan.
 * Identifies missing information, resolves dependencies, and orders tasks.
 */
@Component
public class PlannerAgent implements Agent {

    private static final Logger log = LoggerFactory.getLogger(PlannerAgent.class);

    private final StreamTitleGenerator titleGenerator;
    private final StreamScheduler streamScheduler;

    public PlannerAgent(StreamTitleGenerator titleGenerator, StreamScheduler streamScheduler) {
        this.titleGenerator = titleGenerator;
        this.streamScheduler = streamScheduler;
    }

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

    /**
     * Builds an ordered production plan for a validated stream session.
     */
    public ProductionPlan buildPlan(
            StreamSession stream,
            SceneProfile scene,
            int availableAudioMinutes,
            LocalDateTime targetStartTime
    ) {
        int duration = stream.getDurationMinutes();
        int missingAudio = Math.max(0, duration - availableAudioMinutes);

        StreamScheduler.ScheduleAssessment assessment = streamScheduler.assess(targetStartTime);
        String title = titleGenerator.generateTitle(scene.getProfileId(), duration);
        List<String> hashtags = titleGenerator.getHashtags(scene.getProfileId());

        List<String> tasks = new ArrayList<>();
        tasks.add("1. Confirm creative brief for scene '" + scene.getDisplayName() + "' and character continuity");
        tasks.add("2. Prepare scene background (" + scene.getBackgroundAsset() + ") and weather loop (" + scene.getWeatherEffect() + ")");
        if (missingAudio > 0) {
            tasks.add("3. Source/register " + missingAudio + " min of YouTube-safe uplifting lofi audio + ambience (" + scene.getAmbienceTrack() + ")");
        } else {
            tasks.add("3. Reuse " + duration + " min of YouTube-safe lofi audio from library (favourites prioritised)");
        }
        tasks.add("4. Render 15-second seamless animation base loop and overlay elapsed study timer");
        tasks.add("5. Assemble " + duration + "-minute stream video via FFmpeg (" + stream.getResolutionWidth() + "x" + stream.getResolutionHeight() + " @ " + stream.getFrameRate() + "fps)");
        tasks.add("6. Run Quality Assurance checks (duration, resolution, FPS, audio levels, continuity)");
        tasks.add("7. Generate clickbait thumbnail and request explicit user approval before publishing");

        List<String> risks = new ArrayList<>();
        if (missingAudio > 0) {
            risks.add("Audio library currently has " + availableAudioMinutes + " min for '" + scene.getProfileId() + "' (" + missingAudio + " min needed).");
        }
        if ("POOR".equals(assessment.rating()) || "AVERAGE".equals(assessment.rating())) {
            risks.add("Schedule rating is " + assessment.rating() + ": " + assessment.reason());
        }
        if (duration >= 120) {
            risks.add("Long duration (" + duration + " min): must use pre-rendered 15s FFmpeg loop assembly, never continuous rendering.");
        }

        log.info("[PlannerAgent] Built plan for '{}' | Scene: {} | Schedule: {} | Missing audio: {}m",
                stream.getName(), scene.getProfileId(), assessment.rating(), missingAudio);

        return new ProductionPlan(
                stream.getId(),
                stream.getName(),
                scene.getProfileId(),
                scene.getDisplayName(),
                targetStartTime,
                assessment.rating(),
                title,
                hashtags,
                duration,
                availableAudioMinutes,
                missingAudio,
                tasks,
                risks
        );
    }

    public record ValidationResult(boolean valid, String missingFields) {}
}

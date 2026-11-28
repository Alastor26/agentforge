package com.aistreaming.agentforge.agent;

import com.aistreaming.agentforge.model.SceneProfile;
import com.aistreaming.agentforge.model.StreamCharacter;
import com.aistreaming.agentforge.model.StreamSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Creative Director Agent
 *
 * Maintains artistic consistency across scenes, character appearance,
 * lighting mood, and minimal Lofi-Girl-style overlay rules.
 */
@Component
public class CreativeDirectorAgent implements Agent {

    private static final Logger log = LoggerFactory.getLogger(CreativeDirectorAgent.class);

    @Override
    public String getName() {
        return "CreativeDirectorAgent";
    }

    @Override
    public String getDescription() {
        return "Maintains visual consistency, lighting mood, character continuity, and minimal overlay rules.";
    }

    /**
     * Builds a structured creative brief for a stream using the selected scene
     * and one or more participating characters (solo or members-only group study).
     */
    public CreativeBrief buildBrief(StreamSession stream, SceneProfile scene, List<StreamCharacter> characters) {
        boolean isGroupStudy = characters != null && characters.size() > 1;
        String castSummary = (characters == null || characters.isEmpty())
                ? "Default solo character (Home Boy)"
                : characters.stream()
                        .map(c -> c.getDisplayName() + " [" + c.getGender() + "]")
                        .reduce((a, b) -> a + ", " + b)
                        .orElse("Home Boy");

        String animationRealismSpec = "Alive, relatable human & cat motion: subtle breathing, natural blinks, dreamy calm gaze, realistic pen strokes/page turns/mug sips, plus gentle cat breathing, ear twitch & tail curl";
        String overlaySpec = "Minimal Lofi Girl layout: clean screen with subtle elapsed study timer in bottom-right";
        String briefText = String.format(
                "Scene '%s' (%s). Lighting: %s. Cast: %s. Motion: %s. %s",
                scene.getDisplayName(),
                scene.getWeatherEffect(),
                scene.getLightingDescription(),
                castSummary,
                animationRealismSpec,
                overlaySpec
        );

        log.info("[CreativeDirectorAgent] Brief prepared for stream '{}': {}", stream.getName(), briefText);

        return new CreativeBrief(
                scene.getProfileId(),
                scene.getColourPalettePrimary(),
                scene.getColourPaletteSecondary(),
                scene.getWeatherEffect(),
                isGroupStudy,
                castSummary,
                overlaySpec,
                briefText
        );
    }

    public record CreativeBrief(
            String sceneProfileId,
            String primaryColour,
            String secondaryColour,
            String weatherEffect,
            boolean groupStudy,
            String castSummary,
            String overlaySpec,
            String summary
    ) {}
}

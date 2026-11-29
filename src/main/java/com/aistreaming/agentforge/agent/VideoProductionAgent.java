package com.aistreaming.agentforge.agent;

import com.aistreaming.agentforge.config.AgentForgeProperties;
import com.aistreaming.agentforge.model.AudioTrack;
import com.aistreaming.agentforge.model.SceneProfile;
import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.service.FfmpegMediaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Video Production Agent
 *
 * Coordinates media assembly via {@link FfmpegMediaService}:
 * 1. Renders a short base video loop (e.g., 15 seconds)
 * 2. Mixes YouTube-safe music + scene-matched ambience
 * 3. Assembles the target-duration stream MP4 with A/V sync and elapsed timer overlay
 */
@Component
public class VideoProductionAgent implements Agent {

    private static final Logger log = LoggerFactory.getLogger(VideoProductionAgent.class);

    private final FfmpegMediaService mediaService;
    private final AgentForgeProperties properties;

    public VideoProductionAgent(FfmpegMediaService mediaService, AgentForgeProperties properties) {
        this.mediaService = mediaService;
        this.properties = properties;
    }

    @Override
    public String getName() {
        return "VideoProductionAgent";
    }

    @Override
    public String getDescription() {
        return "Renders base animation loops, mixes audio, and assembles synchronized stream videos via FFmpeg.";
    }

    /**
     * Produces a complete stream MP4 for the given session, scene, and selected audio tracks.
     */
    public ProductionResult produceStreamVideo(
            StreamSession session,
            SceneProfile scene,
            List<AudioTrack> musicTracks,
            AudioTrack ambienceTrack,
            int loopSeconds,
            boolean enableTimer
    ) {
        int durationMinutes = session.getDurationMinutes() != null ? session.getDurationMinutes() : 10;
        return produceStreamVideoSeconds(
                session, scene, musicTracks, ambienceTrack, null, loopSeconds, durationMinutes * 60, enableTimer, null
        );
    }

    public ProductionResult produceStreamVideoSeconds(
            StreamSession session,
            SceneProfile scene,
            List<AudioTrack> musicTracks,
            AudioTrack ambienceTrack,
            int loopSeconds,
            int totalSeconds,
            boolean enableTimer,
            String customOutputName
    ) {
        return produceStreamVideoSeconds(
                session, scene, musicTracks, ambienceTrack, null, loopSeconds, totalSeconds, enableTimer, customOutputName
        );
    }

    /**
     * Produces a stream MP4 of exact {@code totalSeconds} duration using crossfade-stitched
     * softer music (48%), continuous scene ambience (30%), and audible character/room foley (22%).
     */
    public ProductionResult produceStreamVideoSeconds(
            StreamSession session,
            SceneProfile scene,
            List<AudioTrack> musicTracks,
            AudioTrack ambienceTrack,
            AudioTrack foleyTrack,
            int loopSeconds,
            int totalSeconds,
            boolean enableTimer,
            String customOutputName
    ) {
        Path workspace = Paths.get(properties.getWorkspace());
        Path visualAsset = resolveVisualAsset(workspace, scene);
        if (!Files.exists(visualAsset)) {
            return new ProductionResult(false, null, "Missing visual asset: " + visualAsset);
        }

        if (musicTracks == null || musicTracks.isEmpty()) {
            return new ProductionResult(false, null,
                    "No YouTube-safe music tracks available in library for scene '" + scene.getProfileId() + "'.");
        }

        List<Path> musicFiles = musicTracks.stream()
                .map(t -> workspace.resolve(t.getFilePath()))
                .filter(Files::exists)
                .toList();
        if (musicFiles.isEmpty()) {
            return new ProductionResult(false, null, "None of the selected music files exist on disk.");
        }

        Path ambienceFile = (ambienceTrack != null && ambienceTrack.getFilePath() != null)
                ? workspace.resolve(ambienceTrack.getFilePath())
                : null;
        Path foleyFile = (foleyTrack != null && foleyTrack.getFilePath() != null)
                ? workspace.resolve(foleyTrack.getFilePath())
                : null;

        int width = session.getResolutionWidth() != null ? session.getResolutionWidth() : 1920;
        int height = session.getResolutionHeight() != null ? session.getResolutionHeight() : 1080;
        int fps = session.getFrameRate() != null ? session.getFrameRate() : 30;

        String slug = (customOutputName != null && !customOutputName.isBlank())
                ? customOutputName
                : "stream-" + session.getId() + "-" + scene.getProfileId();
        Path outputDir = Paths.get(properties.getOutputDir());
        Path mixedAudioPath = outputDir.resolve("segments").resolve(slug + "-audio.m4a");
        Path finalVideoPath = outputDir.resolve(slug + ".mp4");

        // Use animated MP4 directly when available (preserves full 72s multi-action cycle without truncation)
        Path sourceLoopPath;
        boolean isAnimatedMp4 = visualAsset.getFileName().toString().toLowerCase().endsWith(".mp4");
        if (isAnimatedMp4) {
            sourceLoopPath = visualAsset;
            log.info("[VideoProductionAgent] Using full multi-action animated loop directly: {}", sourceLoopPath.getFileName());
        } else {
            Path renderedLoop = outputDir.resolve("segments").resolve(slug + "-loop.mp4");
            FfmpegMediaService.ProcessResult loopRes = mediaService.createVideoLoop(
                    visualAsset, renderedLoop, loopSeconds, width, height, fps
            );
            if (!loopRes.success()) {
                return new ProductionResult(false, null, "Base loop render failed: " + loopRes.error());
            }
            sourceLoopPath = renderedLoop;
        }

        // Balanced study-room mix: warm lofi music (78%) + gentle ambience (12%) + realistic foley (18%: cat, coffee, writing, yawn)
        double musicVol = 0.78;
        double ambienceVol = 0.12;
        double foleyVol = 0.18;

        FfmpegMediaService.ProcessResult audioRes = mediaService.stitchAndMixAudio(
                musicFiles, ambienceFile, foleyFile, mixedAudioPath, musicVol, ambienceVol, foleyVol, totalSeconds
        );
        if (!audioRes.success()) {
            return new ProductionResult(false, null, "Audio mix failed: " + audioRes.error());
        }

        FfmpegMediaService.ProcessResult finalRes = mediaService.assembleStreamVideoSeconds(
                sourceLoopPath, mixedAudioPath, finalVideoPath, totalSeconds, enableTimer, fps
        );
        if (!finalRes.success()) {
            return new ProductionResult(false, null, "Final video assembly failed: " + finalRes.error());
        }

        log.info("[VideoProductionAgent] Produced stream video: {}", finalVideoPath);
        return new ProductionResult(true, finalVideoPath.toAbsolutePath().toString(), null);
    }

    private Path resolveVisualAsset(Path workspace, SceneProfile scene) {
        // Prefer an animated MP4 loop in assets/animations/ if one exists for this scene
        Path animatedLoop = workspace.resolve("assets/animations/" + scene.getProfileId() + ".mp4");
        if (Files.exists(animatedLoop)) {
            return animatedLoop;
        }
        if (scene.getBackgroundAsset() != null && !scene.getBackgroundAsset().isBlank()) {
            Path scenePath = workspace.resolve(scene.getBackgroundAsset());
            if (Files.exists(scenePath)) {
                return scenePath;
            }
        }
        return workspace.resolve("assets/characters/reference_main_character.jpg");
    }

    public record ProductionResult(boolean success, String outputFilePath, String errorMessage) {}
}

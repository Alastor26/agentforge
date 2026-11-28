package com.aistreaming.agentforge.controller;

import com.aistreaming.agentforge.config.AgentForgeProperties;
import com.aistreaming.agentforge.repository.AudioTrackRepository;
import com.aistreaming.agentforge.repository.SceneProfileRepository;
import com.aistreaming.agentforge.repository.StreamCharacterRepository;
import com.aistreaming.agentforge.repository.StreamSessionRepository;
import com.aistreaming.agentforge.service.MediaToolHealthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Exposes platform health, database counts, and media toolchain status.
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final AgentForgeProperties properties;
    private final MediaToolHealthService mediaToolHealthService;
    private final StreamSessionRepository streamRepository;
    private final SceneProfileRepository sceneRepository;
    private final StreamCharacterRepository characterRepository;
    private final AudioTrackRepository audioTrackRepository;

    public HealthController(
            AgentForgeProperties properties,
            MediaToolHealthService mediaToolHealthService,
            StreamSessionRepository streamRepository,
            SceneProfileRepository sceneRepository,
            StreamCharacterRepository characterRepository,
            AudioTrackRepository audioTrackRepository
    ) {
        this.properties = properties;
        this.mediaToolHealthService = mediaToolHealthService;
        this.streamRepository = streamRepository;
        this.sceneRepository = sceneRepository;
        this.characterRepository = characterRepository;
        this.audioTrackRepository = audioTrackRepository;
    }

    @GetMapping
    public Map<String, Object> health() {
        MediaToolHealthService.ToolStatus ffmpeg = mediaToolHealthService.checkFfmpeg();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("application", "AgentForge");
        payload.put("status", "UP");
        payload.put("javaVersion", System.getProperty("java.version"));
        payload.put("workspace", properties.getWorkspace());
        payload.put("ffmpegAvailable", ffmpeg.available());
        payload.put("ffmpegDetail", ffmpeg.detail());
        payload.put("counts", Map.of(
                "streams", streamRepository.count(),
                "sceneProfiles", sceneRepository.count(),
                "characters", characterRepository.count(),
                "audioTracks", audioTrackRepository.count()
        ));
        return payload;
    }
}

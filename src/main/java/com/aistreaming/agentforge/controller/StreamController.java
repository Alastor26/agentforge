package com.aistreaming.agentforge.controller;

import com.aistreaming.agentforge.agent.StreamingAgent;
import com.aistreaming.agentforge.model.AudioTrack;
import com.aistreaming.agentforge.model.PipelineStage;
import com.aistreaming.agentforge.model.SceneProfile;
import com.aistreaming.agentforge.model.StreamCharacter;
import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.model.ThemeAudioProfile;
import com.aistreaming.agentforge.pipeline.ProductionPipelineService;
import com.aistreaming.agentforge.repository.SceneProfileRepository;
import com.aistreaming.agentforge.repository.StreamCharacterRepository;
import com.aistreaming.agentforge.repository.StreamSessionRepository;
import com.aistreaming.agentforge.service.AudioLibraryService;
import com.aistreaming.agentforge.service.ProceduralLofiEngine;
import com.aistreaming.agentforge.service.StreamScheduler;
import com.aistreaming.agentforge.service.StreamTitleGenerator;
import com.aistreaming.agentforge.service.TimeAwareSceneSelector;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST endpoints for managing streams, time-aware scenes, characters, and reusable audio.
 */
@RestController
@RequestMapping("/api")
public class StreamController {

    private final StreamSessionRepository streamRepository;
    private final SceneProfileRepository sceneRepository;
    private final StreamCharacterRepository characterRepository;
    private final ProductionPipelineService pipelineService;
    private final TimeAwareSceneSelector sceneSelector;
    private final StreamTitleGenerator titleGenerator;
    private final StreamScheduler streamScheduler;
    private final AudioLibraryService audioLibraryService;
    private final ProceduralLofiEngine proceduralLofiEngine;

    public StreamController(
            StreamSessionRepository streamRepository,
            SceneProfileRepository sceneRepository,
            StreamCharacterRepository characterRepository,
            ProductionPipelineService pipelineService,
            TimeAwareSceneSelector sceneSelector,
            StreamTitleGenerator titleGenerator,
            StreamScheduler streamScheduler,
            AudioLibraryService audioLibraryService,
            ProceduralLofiEngine proceduralLofiEngine
    ) {
        this.streamRepository = streamRepository;
        this.sceneRepository = sceneRepository;
        this.characterRepository = characterRepository;
        this.pipelineService = pipelineService;
        this.sceneSelector = sceneSelector;
        this.titleGenerator = titleGenerator;
        this.streamScheduler = streamScheduler;
        this.audioLibraryService = audioLibraryService;
        this.proceduralLofiEngine = proceduralLofiEngine;
    }

    @GetMapping("/streams")
    public List<StreamSession> listStreams() {
        return streamRepository.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping("/streams")
    public StreamSession createStream(@RequestBody StreamSession session) {
        return pipelineService.createStreamWithPipeline(session);
    }

    @GetMapping("/streams/{id}")
    public ResponseEntity<Map<String, Object>> getStream(@PathVariable Long id) {
        return streamRepository.findById(id)
                .map(stream -> {
                    List<PipelineStage> stages = pipelineService.getStages(id);
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("stream", stream);
                    body.put("stages", stages);
                    return ResponseEntity.ok(body);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/streams/{id}/plan")
    public ProductionPipelineService.PlanningOutcome planStream(
            @PathVariable Long id,
            @RequestParam(required = false) LocalDateTime startTime
    ) {
        return pipelineService.planStream(id, startTime);
    }

    @PostMapping("/streams/{id}/resume")
    public PipelineStage resumeStream(@PathVariable Long id) {
        return pipelineService.resumeFromFailure(id);
    }

    @PostMapping("/streams/{id}/produce")
    public ProductionPipelineService.MediaProductionOutcome produceStream(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean enableTimer
    ) {
        return pipelineService.produceAndValidate(id, enableTimer);
    }

    @PostMapping("/streams/{id}/produce-preview")
    public ProductionPipelineService.MediaProductionOutcome producePreviewClip(
            @PathVariable Long id,
            @RequestParam(defaultValue = "57") int seconds,
            @RequestParam(defaultValue = "true") boolean enableTimer
    ) {
        return pipelineService.producePreviewClip(id, seconds, enableTimer);
    }

    @PostMapping("/streams/{id}/approve")
    public PipelineStage approveStream(@PathVariable Long id) {
        return pipelineService.approveStream(id);
    }

    @PostMapping("/streams/{id}/schedule")
    public StreamSession scheduleExact(
            @PathVariable Long id,
            @RequestParam LocalDateTime targetTime,
            @RequestParam(defaultValue = "PREMIERE") StreamSession.PublishMode mode
    ) {
        return pipelineService.scheduleExactExecution(id, targetTime, mode);
    }

    @GetMapping("/streams/{id}/metadata")
    public ProductionPipelineService.YoutubeMetadataBundle getStreamMetadata(@PathVariable Long id) {
        return pipelineService.buildMetadataForStream(id);
    }

    @GetMapping("/streams/{id}/broadcast-readiness")
    public StreamingAgent.BroadcastReadiness broadcastReadiness(@PathVariable Long id) {
        return pipelineService.checkBroadcastReadiness(id);
    }

    @GetMapping("/streams/preview-now")
    public Map<String, Object> previewNow(
            @RequestParam(defaultValue = "120") int durationMinutes,
            @RequestParam(required = false) LocalDateTime atTime
    ) {
        LocalDateTime target = atTime != null ? atTime : LocalDateTime.now();
        String sceneId = sceneSelector.selectSceneProfileId(target);
        Map<String, Object> preview = new LinkedHashMap<>();
        preview.put("targetTime", target);
        preview.put("sceneProfileId", sceneId);
        preview.put("selectionSummary", sceneSelector.describeSelection(target));
        preview.put("recommendedTitle", titleGenerator.generateTitle(sceneId, durationMinutes));
        preview.put("titleOptions", titleGenerator.generateAllTitles(sceneId, durationMinutes));
        preview.put("hashtags", titleGenerator.getHashtags(sceneId));
        preview.put("scheduleAssessment", streamScheduler.assess(target));
        preview.put("weeklyBestSchedule", streamScheduler.recommendWeeklySchedule());
        return preview;
    }

    @GetMapping("/scenes")
    public List<SceneProfile> listScenes() {
        return sceneRepository.findByEnabledTrue();
    }

    @GetMapping("/characters")
    public List<StreamCharacter> listCharacters(
            @RequestParam(required = false) StreamCharacter.AccessLevel accessLevel
    ) {
        if (accessLevel != null) {
            return characterRepository.findByAccessLevelAndEnabledTrue(accessLevel);
        }
        return characterRepository.findByEnabledTrue();
    }

    @GetMapping("/audio")
    public List<AudioTrack> listAudio(
            @RequestParam(required = false) String sceneProfileId,
            @RequestParam(defaultValue = "120") int requiredMinutes
    ) {
        if (sceneProfileId != null && !sceneProfileId.isBlank()) {
            return audioLibraryService.recommendForScene(sceneProfileId, requiredMinutes);
        }
        return audioLibraryService.listAllTracks();
    }

    @PostMapping("/audio")
    public AudioTrack registerAudio(@RequestBody AudioTrack track) {
        return audioLibraryService.registerTrack(track);
    }

    @PostMapping("/audio/{id}/favourite")
    public AudioTrack markFavourite(
            @PathVariable Long id,
            @RequestParam(required = false) Double retentionScore
    ) {
        return audioLibraryService.markAsFavourite(id, retentionScore);
    }

    @PostMapping("/audio/generate")
    public ProceduralLofiEngine.BatchGenerationResult generateAudioBatch(
            @RequestBody(required = false) AudioGenerateRequest request
    ) {
        ThemeAudioProfile theme = (request != null && request.theme() != null)
                ? request.theme()
                : ThemeAudioProfile.RAINY_NIGHT_STUDY;
        int count = (request != null && request.count() != null && request.count() > 0)
                ? request.count()
                : 5;
        int durationSeconds = (request != null && request.durationSeconds() != null && request.durationSeconds() > 0)
                ? request.durationSeconds()
                : 180;
        return proceduralLofiEngine.generateBatch(theme, count, durationSeconds);
    }

    @GetMapping("/audio/library")
    public List<AudioLibraryEntry> getAudioLibrary() {
        return audioLibraryService.listAllTracks().stream()
                .map(t -> new AudioLibraryEntry(
                        t.getId(),
                        t.getTitle(),
                        t.getType(),
                        t.getTheme(),
                        t.getBpm(),
                        t.getDurationSeconds(),
                        t.getLufs(),
                        t.getTruePeakDb(),
                        t.getLicenseType(),
                        t.getYoutubeMonetizationSafe(),
                        t.getQaApproved(),
                        t.getIsFavourite(),
                        t.getFilePath()
                ))
                .toList();
    }

    public record AudioGenerateRequest(
            ThemeAudioProfile theme,
            Integer count,
            Integer durationSeconds
    ) {}

    public record AudioLibraryEntry(
            Long id,
            String title,
            AudioTrack.TrackType type,
            String theme,
            Integer bpm,
            Integer durationSeconds,
            Double lufs,
            Double truePeakDb,
            AudioTrack.LicenseType licenseType,
            Boolean youtubeSafe,
            Boolean qaApproved,
            Boolean favourite,
            String filePath
    ) {}
}

package com.aistreaming.agentforge.pipeline;

import com.aistreaming.agentforge.agent.CreativeDirectorAgent;
import com.aistreaming.agentforge.agent.PlannerAgent;
import com.aistreaming.agentforge.agent.ProductionPlan;
import com.aistreaming.agentforge.agent.QualityAssuranceAgent;
import com.aistreaming.agentforge.agent.StreamingAgent;
import com.aistreaming.agentforge.agent.VideoProductionAgent;
import com.aistreaming.agentforge.config.AgentForgeProperties;
import com.aistreaming.agentforge.model.AudioTrack;
import com.aistreaming.agentforge.model.PipelineStage;
import com.aistreaming.agentforge.model.SceneProfile;
import com.aistreaming.agentforge.model.StreamCharacter;
import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.repository.PipelineStageRepository;
import com.aistreaming.agentforge.repository.SceneProfileRepository;
import com.aistreaming.agentforge.repository.StreamCharacterRepository;
import com.aistreaming.agentforge.repository.StreamSessionRepository;
import com.aistreaming.agentforge.service.AudioLibraryService;
import com.aistreaming.agentforge.service.StreamScheduler;
import com.aistreaming.agentforge.service.StreamTitleGenerator;
import com.aistreaming.agentforge.service.TimeAwareSceneSelector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * Coordinates persisted stream creation, stage initialization, planning handoffs,
 * bundled YouTube metadata generation, exact-time scheduling, and recovery via {@link ProductionSupervisor}.
 */
@Service
public class ProductionPipelineService {

    private static final Logger log = LoggerFactory.getLogger(ProductionPipelineService.class);

    private final StreamSessionRepository streamRepository;
    private final PipelineStageRepository stageRepository;
    private final SceneProfileRepository sceneRepository;
    private final StreamCharacterRepository characterRepository;
    private final ProductionSupervisor supervisor;
    private final PlannerAgent plannerAgent;
    private final CreativeDirectorAgent creativeDirectorAgent;
    private final TimeAwareSceneSelector sceneSelector;
    private final StreamScheduler streamScheduler;
    private final StreamTitleGenerator titleGenerator;
    private final AudioLibraryService audioLibraryService;
    private final VideoProductionAgent videoProductionAgent;
    private final QualityAssuranceAgent qaAgent;
    private final StreamingAgent streamingAgent;
    private final AgentForgeProperties properties;

    public ProductionPipelineService(
            StreamSessionRepository streamRepository,
            PipelineStageRepository stageRepository,
            SceneProfileRepository sceneRepository,
            StreamCharacterRepository characterRepository,
            ProductionSupervisor supervisor,
            PlannerAgent plannerAgent,
            CreativeDirectorAgent creativeDirectorAgent,
            TimeAwareSceneSelector sceneSelector,
            StreamScheduler streamScheduler,
            StreamTitleGenerator titleGenerator,
            AudioLibraryService audioLibraryService,
            VideoProductionAgent videoProductionAgent,
            QualityAssuranceAgent qaAgent,
            StreamingAgent streamingAgent,
            AgentForgeProperties properties
    ) {
        this.streamRepository = streamRepository;
        this.stageRepository = stageRepository;
        this.sceneRepository = sceneRepository;
        this.characterRepository = characterRepository;
        this.supervisor = supervisor;
        this.plannerAgent = plannerAgent;
        this.creativeDirectorAgent = creativeDirectorAgent;
        this.sceneSelector = sceneSelector;
        this.streamScheduler = streamScheduler;
        this.titleGenerator = titleGenerator;
        this.audioLibraryService = audioLibraryService;
        this.videoProductionAgent = videoProductionAgent;
        this.qaAgent = qaAgent;
        this.streamingAgent = streamingAgent;
        this.properties = properties;
    }

    /**
     * Saves a stream session and creates all 10 ordered pipeline stages in NOT_STARTED state.
     */
    @Transactional
    public StreamSession createStreamWithPipeline(StreamSession session) {
        StreamSession saved = streamRepository.save(session);
        List<PipelineStage> stages = Arrays.stream(PipelineStage.StageName.values())
                .map(stageName -> buildStage(saved, stageName))
                .toList();
        stageRepository.saveAll(stages);
        log.info("[Pipeline] Created stream '{}' (id={}) with {} pipeline stages.",
                saved.getName(), saved.getId(), stages.size());
        return saved;
    }

    /**
     * Executes REQUIREMENTS validation and PLANNING for a stream session,
     * honoring explicit target times without nudging when provided.
     */
    @Transactional
    public PlanningOutcome planStream(Long streamId, LocalDateTime targetStartTime) {
        StreamSession stream = streamRepository.findById(streamId)
                .orElseThrow(() -> new IllegalArgumentException("Stream not found: " + streamId));

        PipelineStage reqStage = getOrCreateStage(stream, PipelineStage.StageName.REQUIREMENTS, "PlannerAgent");
        PipelineStage planStage = getOrCreateStage(stream, PipelineStage.StageName.PLANNING, "PlannerAgent");

        supervisor.advance(stream, reqStage);
        PlannerAgent.ValidationResult validation = plannerAgent.validate(stream);
        if (!validation.valid()) {
            supervisor.failStage(reqStage, "Missing required fields:\n" + validation.missingFields());
            stream.setStatus(StreamSession.ProductionStatus.AWAITING_INFORMATION);
            stageRepository.save(reqStage);
            streamRepository.save(stream);
            return new PlanningOutcome(false, validation.missingFields(), null, null);
        }
        supervisor.completeStage(reqStage);
        stageRepository.save(reqStage);

        supervisor.advance(stream, planStage);
        LocalDateTime candidateTime = targetStartTime != null ? targetStartTime : stream.getScheduledStart();
        boolean respectExact = candidateTime != null && !Boolean.FALSE.equals(stream.getExactTimeLock());
        LocalDateTime effectiveStart = streamScheduler.resolveExactOrRecommendedStart(candidateTime, respectExact);

        String sceneProfileId = sceneSelector.selectSceneProfileId(effectiveStart);
        SceneProfile scene = sceneRepository.findByProfileId(sceneProfileId)
                .orElseThrow(() -> new IllegalStateException("SceneProfile not seeded: " + sceneProfileId));

        List<StreamCharacter> activeCharacters = characterRepository.findByAccessLevelAndEnabledTrue(
                StreamCharacter.AccessLevel.PUBLIC);
        CreativeDirectorAgent.CreativeBrief brief = creativeDirectorAgent.buildBrief(stream, scene, activeCharacters);

        int availableAudioMinutes = audioLibraryService.estimateAvailableMinutes(sceneProfileId);
        ProductionPlan plan = plannerAgent.buildPlan(stream, scene, availableAudioMinutes, effectiveStart);

        stream.setScheduledStart(effectiveStart);
        stream.setVisualTheme(scene.getDisplayName());
        stream.setStatus(StreamSession.ProductionStatus.PLANNED);
        planStage.setNotes("Scene=" + sceneProfileId + " | Title=" + plan.generatedTitle());
        supervisor.completeStage(planStage);

        stageRepository.save(planStage);
        streamRepository.save(stream);

        return new PlanningOutcome(true, null, plan, brief);
    }

    /**
     * Schedules a stream/live/premiere for an EXACT user-specified wall-clock timestamp.
     * Never nudges the requested timestamp.
     */
    @Transactional
    public StreamSession scheduleExactExecution(
            Long streamId,
            LocalDateTime exactTargetTime,
            StreamSession.PublishMode mode
    ) {
        if (exactTargetTime == null) {
            throw new IllegalArgumentException("Exact targetTime is required.");
        }
        StreamSession stream = streamRepository.findById(streamId)
                .orElseThrow(() -> new IllegalArgumentException("Stream not found: " + streamId));

        stream.setScheduledStart(exactTargetTime);
        stream.setExactTimeLock(true);
        stream.setTriggeredAt(null);
        if (mode != null) {
            stream.setPublishMode(mode);
        }

        String sceneProfileId = sceneSelector.selectSceneProfileId(exactTargetTime);
        sceneRepository.findByProfileId(sceneProfileId)
                .ifPresent(scene -> stream.setVisualTheme(scene.getDisplayName()));

        if (stream.getAssembledVideoPath() != null && Files.exists(Paths.get(stream.getAssembledVideoPath()))) {
            stream.setStatus(StreamSession.ProductionStatus.SCHEDULED);
        } else {
            stream.setStatus(StreamSession.ProductionStatus.PLANNED);
        }
        StreamSession saved = streamRepository.save(stream);
        log.info("[Pipeline] Locked exact schedule for stream {} -> {} (mode={}, status={})",
                saved.getId(), exactTargetTime, saved.getPublishMode(), saved.getStatus());
        return saved;
    }

    /**
     * Executes video assembly and Quality Assurance for a planned stream, generates & writes
     * the complete YouTube upload bundle (Title, Description, Hashtags, Thumbnail), and pauses at USER_APPROVAL.
     */
    @Transactional
    public MediaProductionOutcome produceAndValidate(Long streamId, boolean enableTimer) {
        StreamSession stream = streamRepository.findById(streamId)
                .orElseThrow(() -> new IllegalArgumentException("Stream not found: " + streamId));

        LocalDateTime refTime = stream.getScheduledStart() != null ? stream.getScheduledStart() : LocalDateTime.now();
        String sceneId = sceneSelector.selectSceneProfileId(refTime);
        SceneProfile scene = sceneRepository.findByProfileId(sceneId)
                .orElseThrow(() -> new IllegalStateException("SceneProfile not found: " + sceneId));

        PipelineStage assemblyStage = getOrCreateStage(stream, PipelineStage.StageName.VIDEO_ASSEMBLY, "VideoProductionAgent");
        PipelineStage qaStage = getOrCreateStage(stream, PipelineStage.StageName.QUALITY_ASSURANCE, "QualityAssuranceAgent");
        PipelineStage approvalStage = getOrCreateStage(stream, PipelineStage.StageName.USER_APPROVAL, "ProductionSupervisor");

        supervisor.advance(stream, assemblyStage);
        int durationMinutes = stream.getDurationMinutes() != null ? stream.getDurationMinutes() : 10;
        List<AudioTrack> musicTracks = audioLibraryService.recommendForScene(sceneId, durationMinutes).stream()
                .filter(t -> t.getType() == AudioTrack.TrackType.MUSIC)
                .toList();
        List<AudioTrack> allSceneTracks = audioLibraryService.recommendForScene(sceneId, 0);
        AudioTrack ambience = allSceneTracks.stream()
                .filter(t -> t.getType() == AudioTrack.TrackType.AMBIENCE)
                .findFirst()
                .orElse(null);
        AudioTrack foley = allSceneTracks.stream()
                .filter(t -> t.getType() == AudioTrack.TrackType.SOUND_EFFECT)
                .findFirst()
                .orElse(null);

        VideoProductionAgent.ProductionResult prodResult = videoProductionAgent.produceStreamVideoSeconds(
                stream, scene, musicTracks, ambience, foley, 72, durationMinutes * 60, enableTimer, null
        );
        if (!prodResult.success()) {
            supervisor.failStage(assemblyStage, prodResult.errorMessage());
            stream.setStatus(StreamSession.ProductionStatus.FAILED);
            stageRepository.save(assemblyStage);
            streamRepository.save(stream);
            return MediaProductionOutcome.failure(null, null, prodResult.errorMessage());
        }

        YoutubeMetadataBundle metadata = createAndSaveMetadataBundle(
                Paths.get(prodResult.outputFilePath()), scene, durationMinutes
        );
        stream.setAssembledVideoPath(prodResult.outputFilePath());
        stream.setMetadataBundlePath(metadata.metadataFilePath());

        assemblyStage.setNotes("Output=" + prodResult.outputFilePath());
        supervisor.completeStage(assemblyStage);
        stageRepository.save(assemblyStage);

        supervisor.advance(stream, qaStage);
        QualityAssuranceAgent.QaReport qaReport = qaAgent.validateOutput(Paths.get(prodResult.outputFilePath()), stream);
        if (!qaReport.passed()) {
            String defects = String.join("; ", qaReport.defects());
            supervisor.failStage(qaStage, defects);
            stream.setStatus(StreamSession.ProductionStatus.FAILED);
            stageRepository.save(qaStage);
            streamRepository.save(stream);
            return MediaProductionOutcome.failure(prodResult.outputFilePath(), qaReport, defects);
        }

        supervisor.completeStage(qaStage);
        stageRepository.save(qaStage);

        supervisor.requestApproval(approvalStage, "Inspect output at: " + prodResult.outputFilePath());
        stream.setStatus(StreamSession.ProductionStatus.AWAITING_APPROVAL);
        stageRepository.save(approvalStage);
        streamRepository.save(stream);

        return MediaProductionOutcome.success(prodResult.outputFilePath(), qaReport, metadata);
    }

    /**
     * Produces a clip of {@code durationSeconds} with full audio (music + ambience + cat/coffee/writing/yawn foley)
     * and ALWAYS returns + saves the bundled YouTube metadata (Title, Description, Hashtags, Thumbnail).
     */
    public MediaProductionOutcome producePreviewClip(Long streamId, int durationSeconds, boolean enableTimer) {
        StreamSession stream = streamRepository.findById(streamId)
                .orElseThrow(() -> new IllegalArgumentException("Stream not found: " + streamId));

        LocalDateTime refTime = stream.getScheduledStart() != null ? stream.getScheduledStart() : LocalDateTime.now();
        String sceneId = sceneSelector.selectSceneProfileId(refTime);
        SceneProfile scene = sceneRepository.findByProfileId(sceneId)
                .orElseThrow(() -> new IllegalStateException("SceneProfile not found: " + sceneId));

        int requiredMinutes = Math.max(1, (durationSeconds + 59) / 60);
        List<AudioTrack> musicTracks = audioLibraryService.recommendForScene(sceneId, requiredMinutes).stream()
                .filter(t -> t.getType() == AudioTrack.TrackType.MUSIC)
                .toList();
        List<AudioTrack> allSceneTracks = audioLibraryService.recommendForScene(sceneId, 0);
        AudioTrack ambience = allSceneTracks.stream()
                .filter(t -> t.getType() == AudioTrack.TrackType.AMBIENCE)
                .findFirst()
                .orElse(null);
        AudioTrack foley = allSceneTracks.stream()
                .filter(t -> t.getType() == AudioTrack.TrackType.SOUND_EFFECT)
                .findFirst()
                .orElse(null);

        String previewName = "homeboy-" + sceneId + "-preview-" + durationSeconds + "s";
        VideoProductionAgent.ProductionResult prodResult = videoProductionAgent.produceStreamVideoSeconds(
                stream, scene, musicTracks, ambience, foley, 72, durationSeconds, enableTimer, previewName
        );
        if (!prodResult.success()) {
            return MediaProductionOutcome.failure(null, null, prodResult.errorMessage());
        }

        YoutubeMetadataBundle metadata = createAndSaveMetadataBundle(
                Paths.get(prodResult.outputFilePath()), scene, Math.max(1, (durationSeconds + 30) / 60)
        );
        return MediaProductionOutcome.success(prodResult.outputFilePath(), null, metadata);
    }

    /**
     * Generates the YouTube Title, Description, Hashtags, and Thumbnail bundle for a stream's active scene/duration.
     */
    public YoutubeMetadataBundle buildMetadataForStream(Long streamId) {
        StreamSession stream = streamRepository.findById(streamId)
                .orElseThrow(() -> new IllegalArgumentException("Stream not found: " + streamId));
        LocalDateTime refTime = stream.getScheduledStart() != null ? stream.getScheduledStart() : LocalDateTime.now();
        String sceneId = sceneSelector.selectSceneProfileId(refTime);
        SceneProfile scene = sceneRepository.findByProfileId(sceneId)
                .orElseThrow(() -> new IllegalStateException("SceneProfile not found: " + sceneId));
        int durationMinutes = stream.getDurationMinutes() != null ? stream.getDurationMinutes() : 30;
        Path videoPath = stream.getAssembledVideoPath() != null ? Paths.get(stream.getAssembledVideoPath()) : null;
        return buildBundleObject(videoPath, scene, durationMinutes, stream.getMetadataBundlePath());
    }

    /**
     * Records explicit user approval so the stream is cleared for broadcast or exact-time scheduled launch.
     */
    @Transactional
    public PipelineStage approveStream(Long streamId) {
        StreamSession stream = streamRepository.findById(streamId)
                .orElseThrow(() -> new IllegalArgumentException("Stream not found: " + streamId));
        PipelineStage approvalStage = getOrCreateStage(stream, PipelineStage.StageName.USER_APPROVAL, "ProductionSupervisor");
        supervisor.completeStage(approvalStage);
        approvalStage.setNotes("Explicitly approved by user at " + LocalDateTime.now());

        if (Boolean.TRUE.equals(stream.getExactTimeLock())
                && stream.getScheduledStart() != null
                && stream.getScheduledStart().isAfter(LocalDateTime.now())) {
            stream.setStatus(StreamSession.ProductionStatus.SCHEDULED);
        } else {
            stream.setStatus(StreamSession.ProductionStatus.COMPLETED);
        }
        streamRepository.save(stream);
        return stageRepository.save(approvalStage);
    }

    /**
     * Checks whether the stream is technically and policy-ready for YouTube RTMP broadcasting.
     */
    public StreamingAgent.BroadcastReadiness checkBroadcastReadiness(Long streamId) {
        StreamSession stream = streamRepository.findById(streamId)
                .orElseThrow(() -> new IllegalArgumentException("Stream not found: " + streamId));
        PipelineStage assemblyStage = stageRepository.findByStreamIdAndStageName(streamId, PipelineStage.StageName.VIDEO_ASSEMBLY)
                .orElse(null);
        PipelineStage approvalStage = stageRepository.findByStreamIdAndStageName(streamId, PipelineStage.StageName.USER_APPROVAL)
                .orElse(null);

        Path outputPath = null;
        if (stream.getAssembledVideoPath() != null) {
            outputPath = Paths.get(stream.getAssembledVideoPath());
        } else if (assemblyStage != null && assemblyStage.getNotes() != null && assemblyStage.getNotes().startsWith("Output=")) {
            outputPath = Paths.get(assemblyStage.getNotes().substring("Output=".length()));
        }
        boolean approved = approvalStage != null && approvalStage.getStatus() == StreamSession.ProductionStatus.COMPLETED;
        return streamingAgent.checkReadiness(stream, outputPath, approved);
    }

    /**
     * Resumes a stream from its failed or interrupted stage without resetting completed stages.
     */
    @Transactional
    public PipelineStage resumeFromFailure(Long streamId) {
        StreamSession stream = streamRepository.findById(streamId)
                .orElseThrow(() -> new IllegalArgumentException("Stream not found: " + streamId));

        List<PipelineStage> stages = stageRepository.findByStreamIdOrderByIdAsc(streamId);
        PipelineStage failed = stages.stream()
                .filter(s -> s.getStatus() == StreamSession.ProductionStatus.FAILED)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No failed stage found for stream: " + streamId));

        supervisor.retryStage(failed);
        if (failed.getStatus() == StreamSession.ProductionStatus.FAILED) {
            return stageRepository.save(failed);
        }
        stream.setStatus(StreamSession.ProductionStatus.IN_PROGRESS);
        streamRepository.save(stream);
        return stageRepository.save(failed);
    }

    public List<PipelineStage> getStages(Long streamId) {
        return stageRepository.findByStreamIdOrderByIdAsc(streamId);
    }

    private YoutubeMetadataBundle createAndSaveMetadataBundle(Path videoPath, SceneProfile scene, int durationMinutes) {
        String baseName = videoPath.getFileName().toString().replaceFirst("\\.[^.]+$", "");
        Path metaTxtPath = videoPath.getParent().resolve(baseName + "-youtube-metadata.txt");
        YoutubeMetadataBundle bundle = buildBundleObject(videoPath, scene, durationMinutes, metaTxtPath.toAbsolutePath().toString());
        try {
            String content = String.format("""
                    VIDEO FILE:
                    %s

                    THUMBNAIL FILE:
                    %s

                    TITLE:
                    %s

                    ALTERNATIVE TITLES:
                    %s

                    DESCRIPTION:
                    %s

                    HASHTAGS / TAGS:
                    %s
                    """,
                    bundle.videoFilePath(),
                    bundle.thumbnailFilePath(),
                    bundle.title(),
                    String.join("\n", bundle.alternativeTitles()),
                    bundle.description().trim(),
                    String.join(" ", bundle.hashtags())
            );
            Files.writeString(metaTxtPath, content, StandardCharsets.UTF_8);
            log.info("[Pipeline] Saved companion YouTube metadata bundle -> {}", metaTxtPath.getFileName());
        } catch (Exception ex) {
            log.warn("[Pipeline] Could not write metadata bundle {}: {}", metaTxtPath, ex.getMessage());
        }
        return bundle;
    }

    private YoutubeMetadataBundle buildBundleObject(Path videoPath, SceneProfile scene, int durationMinutes, String metaFilePath) {
        String sceneId = scene.getProfileId();
        String title = titleGenerator.generateTitle(sceneId, durationMinutes);
        List<String> alternatives = titleGenerator.generateAllTitles(sceneId, durationMinutes);
        List<String> hashtags = titleGenerator.getHashtags(sceneId);
        String description = titleGenerator.generateDescription(
                sceneId,
                durationMinutes,
                "Home Boy study space (" + scene.getDisplayName() + ") — cozy focus music + rain & room sounds."
        );
        Path workspace = Paths.get(properties.getWorkspace());
        String thumbPath = scene.getBackgroundAsset() != null
                ? workspace.resolve(scene.getBackgroundAsset()).toAbsolutePath().toString()
                : workspace.resolve("assets/backgrounds/night_rain_study.jpg").toAbsolutePath().toString();

        return new YoutubeMetadataBundle(
                videoPath != null ? videoPath.toAbsolutePath().toString() : null,
                thumbPath,
                title,
                alternatives,
                description,
                hashtags,
                metaFilePath
        );
    }

    private PipelineStage buildStage(StreamSession stream, PipelineStage.StageName name) {
        PipelineStage stage = new PipelineStage();
        stage.setStream(stream);
        stage.setStageName(name);
        stage.setAssignedAgent(defaultAgentForStage(name));
        stage.setStatus(StreamSession.ProductionStatus.NOT_STARTED);
        return stage;
    }

    private PipelineStage getOrCreateStage(StreamSession stream, PipelineStage.StageName name, String agent) {
        return stageRepository.findByStreamIdAndStageName(stream.getId(), name)
                .orElseGet(() -> {
                    PipelineStage created = buildStage(stream, name);
                    created.setAssignedAgent(agent);
                    return stageRepository.save(created);
                });
    }

    private String defaultAgentForStage(PipelineStage.StageName stageName) {
        return switch (stageName) {
            case REQUIREMENTS, PLANNING -> "PlannerAgent";
            case ASSET_PREPARATION -> "CreativeDirectorAgent";
            case ANIMATION_AUDIO -> "AudioAgent";
            case VIDEO_ASSEMBLY -> "VideoProductionAgent";
            case QUALITY_ASSURANCE -> "QualityAssuranceAgent";
            case USER_APPROVAL -> "ProductionSupervisor";
            case STREAM_CONFIGURATION, BROADCASTING, MONITORING -> "StreamingAgent";
        };
    }

    public record PlanningOutcome(
            boolean success,
            String error,
            ProductionPlan plan,
            CreativeDirectorAgent.CreativeBrief creativeBrief
    ) {}

    public record YoutubeMetadataBundle(
            String videoFilePath,
            String thumbnailFilePath,
            String title,
            List<String> alternativeTitles,
            String description,
            List<String> hashtags,
            String metadataFilePath
    ) {}

    public record MediaProductionOutcome(
            boolean success,
            String outputFilePath,
            String thumbnailFilePath,
            String title,
            String description,
            List<String> hashtags,
            String metadataFilePath,
            QualityAssuranceAgent.QaReport qaReport,
            String error
    ) {
        public static MediaProductionOutcome success(
                String videoPath,
                QualityAssuranceAgent.QaReport qaReport,
                YoutubeMetadataBundle meta
        ) {
            return new MediaProductionOutcome(
                    true,
                    videoPath,
                    meta != null ? meta.thumbnailFilePath() : null,
                    meta != null ? meta.title() : null,
                    meta != null ? meta.description() : null,
                    meta != null ? meta.hashtags() : List.of(),
                    meta != null ? meta.metadataFilePath() : null,
                    qaReport,
                    null
            );
        }

        public static MediaProductionOutcome failure(
                String videoPath,
                QualityAssuranceAgent.QaReport qaReport,
                String error
        ) {
            return new MediaProductionOutcome(
                    false, videoPath, null, null, null, List.of(), null, qaReport, error
            );
        }
    }
}

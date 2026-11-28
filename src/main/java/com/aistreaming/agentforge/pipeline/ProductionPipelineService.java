package com.aistreaming.agentforge.pipeline;

import com.aistreaming.agentforge.agent.CreativeDirectorAgent;
import com.aistreaming.agentforge.agent.PlannerAgent;
import com.aistreaming.agentforge.agent.ProductionPlan;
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
import com.aistreaming.agentforge.service.TimeAwareSceneSelector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * Coordinates persisted stream creation, stage initialization, planning handoffs,
 * and stage-level failure recovery using {@link ProductionSupervisor}.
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
    private final AudioLibraryService audioLibraryService;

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
            AudioLibraryService audioLibraryService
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
        this.audioLibraryService = audioLibraryService;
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
     * selecting the time-aware scene and generating a structured {@link ProductionPlan}.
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
        LocalDateTime effectiveStart = targetStartTime != null
                ? targetStartTime
                : (stream.getScheduledStart() != null
                    ? stream.getScheduledStart()
                    : streamScheduler.recommendGoLiveTime(LocalDateTime.now()));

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
}

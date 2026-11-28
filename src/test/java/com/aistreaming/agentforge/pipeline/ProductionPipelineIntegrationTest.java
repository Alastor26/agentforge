package com.aistreaming.agentforge.pipeline;

import com.aistreaming.agentforge.model.PipelineStage;
import com.aistreaming.agentforge.model.StreamCharacter;
import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.repository.SceneProfileRepository;
import com.aistreaming.agentforge.repository.StreamCharacterRepository;
import com.aistreaming.agentforge.repository.StreamSessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:file:pipeline_test?mode=memory&cache=shared",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ProductionPipelineIntegrationTest {

    @Autowired
    private ProductionPipelineService pipelineService;

    @Autowired
    private StreamSessionRepository streamRepository;

    @Autowired
    private SceneProfileRepository sceneRepository;

    @Autowired
    private StreamCharacterRepository characterRepository;

    @Test
    void seedsDefaultDataAndPlansTimeAwareStream() {
        assertEquals(5, sceneRepository.count());
        assertTrue(characterRepository.findByCharacterId("homeboy-main").isPresent());
        assertEquals(StreamCharacter.Gender.MALE,
                characterRepository.findByCharacterId("homeboy-main").orElseThrow().getGender());

        List<StreamSession> streams = streamRepository.findAll();
        assertFalse(streams.isEmpty());
        StreamSession defaultStream = streams.get(0);

        ProductionPipelineService.PlanningOutcome nightOutcome = pipelineService.planStream(
                defaultStream.getId(),
                LocalDateTime.of(2026, 11, 29, 21, 0)
        );
        assertTrue(nightOutcome.success());
        assertEquals("night-rain", nightOutcome.plan().selectedSceneProfileId());
        assertEquals("EXCELLENT", nightOutcome.plan().scheduleRating());
        assertFalse(nightOutcome.creativeBrief().groupStudy());
        assertTrue(nightOutcome.creativeBrief().castSummary().contains("Home Boy"));

        List<PipelineStage> stages = pipelineService.getStages(defaultStream.getId());
        assertEquals(10, stages.size());
        assertEquals(StreamSession.ProductionStatus.COMPLETED, stages.get(0).getStatus());
        assertEquals(StreamSession.ProductionStatus.COMPLETED, stages.get(1).getStatus());
    }

    @Test
    void failsValidationOnIncompleteStreamAndResumesFromFailure() {
        StreamSession incomplete = new StreamSession();
        incomplete.setName("Incomplete Test");
        StreamSession saved = pipelineService.createStreamWithPipeline(incomplete);

        ProductionPipelineService.PlanningOutcome outcome = pipelineService.planStream(
                saved.getId(),
                LocalDateTime.of(2026, 4, 15, 14, 0)
        );
        assertFalse(outcome.success());
        assertNotNull(outcome.error());
        assertTrue(outcome.error().contains("Target platform"));

        PipelineStage retried = pipelineService.resumeFromFailure(saved.getId());
        assertEquals(PipelineStage.StageName.REQUIREMENTS, retried.getStageName());
        assertEquals(1, retried.getRetryCount());
        assertEquals(StreamSession.ProductionStatus.IN_PROGRESS, retried.getStatus());
    }
}

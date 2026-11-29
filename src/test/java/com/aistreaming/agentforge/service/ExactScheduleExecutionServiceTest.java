package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.agent.StreamingAgent;
import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.pipeline.ProductionPipelineService;
import com.aistreaming.agentforge.repository.StreamSessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:file:exact_sched_test?mode=memory&cache=shared",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ExactScheduleExecutionServiceTest {

    @Autowired
    private StreamSessionRepository streamRepository;

    @Autowired
    private ProductionPipelineService pipelineService;

    @Autowired
    private ExactScheduleExecutionService executionService;

    @TempDir
    Path tempDir;

    @Test
    void doesNotTriggerBeforeTargetTimeAndTriggersExactlyWhenDue() throws Exception {
        Path dummyVideo = tempDir.resolve("premiere-ready.mp4");
        Files.writeString(dummyVideo, "mp4-placeholder");

        StreamSession s = new StreamSession();
        s.setName("Exact Premiere Test");
        s.setDurationMinutes(30);
        s.setAssembledVideoPath(dummyVideo.toAbsolutePath().toString());
        StreamSession saved = pipelineService.createStreamWithPipeline(s);

        LocalDateTime futureTime = LocalDateTime.now().plusHours(2);
        StreamSession locked = pipelineService.scheduleExactExecution(
                saved.getId(), futureTime, StreamSession.PublishMode.PREMIERE
        );
        assertEquals(futureTime, locked.getScheduledStart());
        assertEquals(StreamSession.ProductionStatus.SCHEDULED, locked.getStatus());
        assertTrue(Boolean.TRUE.equals(locked.getExactTimeLock()));

        // Should NOT fire early
        executionService.tickScheduledStreams();
        StreamSession stillWaiting = streamRepository.findById(saved.getId()).orElseThrow();
        assertNull(stillWaiting.getTriggeredAt());
        assertEquals(StreamSession.ProductionStatus.SCHEDULED, stillWaiting.getStatus());

        // Move exact scheduledStart into the due window and tick
        stillWaiting.setScheduledStart(LocalDateTime.now().minusSeconds(1));
        streamRepository.save(stillWaiting);
        executionService.tickScheduledStreams();

        StreamSession fired = streamRepository.findById(saved.getId()).orElseThrow();
        assertNotNull(fired.getTriggeredAt());
        assertEquals(StreamSession.ProductionStatus.COMPLETED, fired.getStatus());
    }
}

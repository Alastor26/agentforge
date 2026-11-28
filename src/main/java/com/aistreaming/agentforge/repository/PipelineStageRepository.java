package com.aistreaming.agentforge.repository;

import com.aistreaming.agentforge.model.PipelineStage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Persistence repository for {@link PipelineStage} entities.
 */
public interface PipelineStageRepository extends JpaRepository<PipelineStage, Long> {

    List<PipelineStage> findByStreamIdOrderByIdAsc(Long streamId);

    Optional<PipelineStage> findByStreamIdAndStageName(Long streamId, PipelineStage.StageName stageName);
}

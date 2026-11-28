package com.aistreaming.agentforge.repository;

import com.aistreaming.agentforge.model.StreamSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Persistence repository for {@link StreamSession} entities.
 */
public interface StreamSessionRepository extends JpaRepository<StreamSession, Long> {

    List<StreamSession> findByStatus(StreamSession.ProductionStatus status);

    List<StreamSession> findAllByOrderByCreatedAtDesc();
}

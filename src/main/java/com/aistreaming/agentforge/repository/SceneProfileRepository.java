package com.aistreaming.agentforge.repository;

import com.aistreaming.agentforge.model.SceneProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Persistence repository for time-aware {@link SceneProfile} configurations.
 */
public interface SceneProfileRepository extends JpaRepository<SceneProfile, Long> {

    Optional<SceneProfile> findByProfileId(String profileId);

    List<SceneProfile> findByEnabledTrue();
}

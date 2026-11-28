package com.aistreaming.agentforge.repository;

import com.aistreaming.agentforge.model.StreamCharacter;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Persistence repository for reusable {@link StreamCharacter} entries.
 */
public interface StreamCharacterRepository extends JpaRepository<StreamCharacter, Long> {

    Optional<StreamCharacter> findByCharacterId(String characterId);

    List<StreamCharacter> findByEnabledTrue();

    List<StreamCharacter> findByAccessLevelAndEnabledTrue(StreamCharacter.AccessLevel accessLevel);
}

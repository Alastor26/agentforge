package com.aistreaming.agentforge.repository;

import com.aistreaming.agentforge.model.AudioTrack;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Persistence repository for reusable {@link AudioTrack} entries.
 */
public interface AudioTrackRepository extends JpaRepository<AudioTrack, Long> {

    List<AudioTrack> findByYoutubeMonetizationSafeTrue();

    List<AudioTrack> findByIsFavouriteTrueAndYoutubeMonetizationSafeTrue();

    List<AudioTrack> findByTypeAndYoutubeMonetizationSafeTrue(AudioTrack.TrackType type);
}

package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.model.AudioTrack;
import com.aistreaming.agentforge.repository.AudioTrackRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * AudioLibraryService
 *
 * Manages the reusable audio library across all streams.
 *
 * Key principles:
 * - Tracks are NEVER discarded — always stored for future reuse
 * - Popular/high-retention tracks are flagged as favourites and prioritised
 * - ALL tracks must be verified YouTube-monetization-safe before use
 * - Tracks tagged with compatible scenes so the right audio matches the right visual
 * - System checks library FIRST before sourcing new audio
 */
@Service
public class AudioLibraryService {

    private static final Logger log = LoggerFactory.getLogger(AudioLibraryService.class);

    private final AudioTrackRepository audioTrackRepository;

    public AudioLibraryService(AudioTrackRepository audioTrackRepository) {
        this.audioTrackRepository = audioTrackRepository;
    }

    /**
     * Register a reusable audio track in the SQLite library.
     * Automatically assigns a normalized storage path if missing.
     */
    @Transactional
    public AudioTrack registerTrack(AudioTrack track) {
        if (track.getFilePath() == null || track.getFilePath().isBlank()) {
            track.setFilePath(generateStoragePath(track));
        }
        AudioTrack saved = audioTrackRepository.save(track);
        log.info("[AudioLibrary] Registered track '{}' ({}) | YouTubeSafe: {}",
                saved.getTitle(), saved.getLicenseType(), isYouTubeSafe(saved));
        return saved;
    }

    /**
     * List all registered tracks in the library.
     */
    public List<AudioTrack> listAllTracks() {
        return audioTrackRepository.findAll();
    }

    /**
     * Recommend the best audio tracks for a given scene profile.
     * Priority: favourite + scene-compatible + highest retention score + least recently overused.
     */
    public List<AudioTrack> recommendForScene(String sceneProfileId, int requiredMinutes) {
        log.info("[AudioLibrary] Finding tracks for scene '{}' — need {}min of audio",
                sceneProfileId, requiredMinutes);

        List<AudioTrack> candidates = audioTrackRepository.findByYoutubeMonetizationSafeTrue().stream()
                .filter(this::isYouTubeSafe)
                .filter(track -> isCompatibleWithScene(track, sceneProfileId))
                .sorted(Comparator
                        .comparing((AudioTrack t) -> Boolean.TRUE.equals(t.getIsFavourite())).reversed()
                        .thenComparing(t -> t.getAvgRetentionScore() != null ? t.getAvgRetentionScore() : 0.0,
                                Comparator.reverseOrder())
                        .thenComparingInt(t -> t.getTimesUsed() != null ? t.getTimesUsed() : 0))
                .toList();

        if (requiredMinutes <= 0) {
            return candidates;
        }

        List<AudioTrack> selected = new ArrayList<>();
        int accumulatedSeconds = 0;
        int targetSeconds = requiredMinutes * 60;
        for (AudioTrack track : candidates) {
            selected.add(track);
            accumulatedSeconds += track.getDurationSeconds() != null ? track.getDurationSeconds() : 0;
            if (accumulatedSeconds >= targetSeconds) {
                break;
            }
        }
        return selected;
    }

    /**
     * Mark a track as a favourite based on viewer retention data.
     * Favourite tracks are always considered first for new streams.
     */
    @Transactional
    public AudioTrack markAsFavourite(Long trackId, Double retentionScore) {
        AudioTrack track = audioTrackRepository.findById(trackId)
                .orElseThrow(() -> new IllegalArgumentException("Audio track not found: " + trackId));
        track.setIsFavourite(true);
        if (retentionScore != null) {
            track.setAvgRetentionScore(retentionScore);
        }
        AudioTrack saved = audioTrackRepository.save(track);
        log.info("[AudioLibrary] Track {} ('{}') marked as FAVOURITE — retention score: {}",
                trackId, saved.getTitle(), retentionScore);
        return saved;
    }

    /**
     * Record that a track was used in a stream.
     * Updates timesUsed, firstUsedAt, lastUsedAt — feeds the reuse priority system.
     */
    @Transactional
    public AudioTrack recordUsage(Long trackId, Long streamSessionId) {
        AudioTrack track = audioTrackRepository.findById(trackId)
                .orElseThrow(() -> new IllegalArgumentException("Audio track not found: " + trackId));
        LocalDateTime now = LocalDateTime.now();
        if (track.getFirstUsedAt() == null) {
            track.setFirstUsedAt(now);
        }
        track.setLastUsedAt(now);
        track.setTimesUsed((track.getTimesUsed() != null ? track.getTimesUsed() : 0) + 1);
        AudioTrack saved = audioTrackRepository.save(track);
        log.info("[AudioLibrary] Track {} ('{}') used in stream {} (total uses: {})",
                trackId, saved.getTitle(), streamSessionId, saved.getTimesUsed());
        return saved;
    }

    /**
     * Safety gate: verify a track is YouTube-monetization-safe before it
     * can be assigned to a stream. Tracks with UNKNOWN or NC licenses are blocked.
     */
    public boolean isYouTubeSafe(AudioTrack track) {
        if (track.getLicenseType() == null || track.getLicenseType() == AudioTrack.LicenseType.UNKNOWN) {
            log.warn("[AudioLibrary] Track '{}' — license UNKNOWN. BLOCKED from use.", track.getTitle());
            return false;
        }
        if (track.getLicenseType() == AudioTrack.LicenseType.CREATIVE_COMMONS_BY_NC) {
            log.warn("[AudioLibrary] Track '{}' — CC-BY-NC license. NOT safe for monetized YouTube.", track.getTitle());
            return false;
        }
        if (!Boolean.TRUE.equals(track.getYoutubeMonetizationSafe())) {
            log.warn("[AudioLibrary] Track '{}' — not verified as YouTube-monetization-safe.", track.getTitle());
            return false;
        }
        return true;
    }

    /**
     * Estimate total audio duration available (in minutes) for a scene.
     * Used by the planner to determine if more tracks need to be sourced.
     */
    public int estimateAvailableMinutes(String sceneProfileId) {
        int totalSeconds = audioTrackRepository.findByYoutubeMonetizationSafeTrue().stream()
                .filter(this::isYouTubeSafe)
                .filter(track -> isCompatibleWithScene(track, sceneProfileId))
                .mapToInt(track -> track.getDurationSeconds() != null ? track.getDurationSeconds() : 0)
                .sum();
        return totalSeconds / 60;
    }

    /**
     * Generate file storage path for a new track.
     * Keeps audio organized by scene and mood.
     *
     * Example: assets/audio/lofi-hiphop/night-rain/cozy-focus-track-01.mp3
     */
    public String generateStoragePath(AudioTrack track) {
        String scene = (track.getCompatibleScenes() != null && !track.getCompatibleScenes().isBlank())
                ? track.getCompatibleScenes().replaceAll("[\\[\\]\"]", "").split(",")[0].trim()
                : "general";
        String genre = (track.getGenre() != null && !track.getGenre().isBlank())
                ? track.getGenre()
                : "unknown";
        String safeTitle = track.getTitle() != null ? track.getTitle() : "untitled";
        String safeName = safeTitle
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (safeName.isBlank()) {
            safeName = "track";
        }
        return String.format("assets/audio/%s/%s/%s.%s",
                genre, scene, safeName, track.getFormat() != null ? track.getFormat() : "mp3");
    }

    private boolean isCompatibleWithScene(AudioTrack track, String sceneProfileId) {
        if (track.getCompatibleScenes() == null || track.getCompatibleScenes().isBlank()) {
            return true;
        }
        String raw = track.getCompatibleScenes().toLowerCase();
        return raw.contains(sceneProfileId.toLowerCase()) || raw.contains("all") || raw.contains("*");
    }
}

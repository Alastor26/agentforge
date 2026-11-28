package com.aistreaming.agentforge.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;
import java.util.List;

/**
 * AudioTrack — represents a single piece of music or ambience in the audio library.
 *
 * Tracks are reusable across streams. The system checks the library first
 * before sourcing new audio. Popular or high-retention tracks are flagged
 * as "favourite" and prioritised for future streams.
 */
@Entity
@Table(name = "audio_tracks")
@Data
@NoArgsConstructor
public class AudioTrack {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // --- Identity ---
    @Column(nullable = false)
    private String title;

    private String artist;

    private String album;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TrackType type;           // MUSIC or AMBIENCE

    // --- File ---
    @Column(nullable = false)
    private String filePath;          // relative to assets/audio/

    private Long fileSizeBytes;

    private Integer durationSeconds;

    private String format;            // mp3, wav, flac, ogg

    private Integer bitrate;          // kbps

    // --- Creative ---
    private String theme;             // e.g. "RAINY_NIGHT_STUDY"
    private String mood;              // e.g. "uplifting-focus", "cozy-night", "spring-morning"
    private String genre;             // e.g. "lofi-hiphop", "ambient", "rain"

    @Column(columnDefinition = "TEXT")
    private String compatibleScenes;  // JSON: ["night-rain", "evening-golden-hour"]

    private String energyLevel;       // LOW / MEDIUM / HIGH
    private Integer bpm;              // beats per minute (null for ambience)

    // --- Quality Assurance & Loudness ---
    private Double lufs;              // measured integrated loudness (target -16.0 LUFS)
    private Double truePeakDb;        // measured max peak dBTP (must be <= -1.0)
    private Boolean qaApproved = false;

    // --- Licensing (critical — YouTube-safe) ---
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LicenseType licenseType;

    private String licenseUrl;
    private String sourceUrl;
    private String attribution;       // required credit text if CC-BY
    private Boolean youtubeMonetizationSafe = false;
    private Boolean commercialUseAllowed = false;

    // --- Reuse tracking ---
    private Integer timesUsed = 0;
    private Boolean isFavourite = false;    // flagged when viewer retention is high
    private Boolean isLoopable = true;
    private Double avgRetentionScore;       // 0.0 – 1.0, updated from analytics

    private LocalDateTime firstUsedAt;
    private LocalDateTime lastUsedAt;
    private LocalDateTime addedAt;

    @PrePersist
    protected void onCreate() { addedAt = LocalDateTime.now(); }

    // --- Tags ---
    @Column(columnDefinition = "TEXT")
    private String tagsJson;          // JSON array of string tags

    public enum TrackType {
        MUSIC,
        AMBIENCE,
        SOUND_EFFECT
    }

    public enum LicenseType {
        ROYALTY_FREE,
        CREATIVE_COMMONS_BY,        // attribution required
        CREATIVE_COMMONS_BY_SA,     // share-alike
        CREATIVE_COMMONS_BY_NC,     // non-commercial only — NOT YouTube monetization safe
        PUBLIC_DOMAIN,
        ORIGINAL,                   // created by this system / user-owned
        SELF_GENERATED_CC0,         // procedurally generated CC0-safe track
        SUBSCRIPTION,               // e.g. Epidemic Sound, Artlist
        UNKNOWN                     // needs verification before use
    }
}

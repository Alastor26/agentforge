package com.aistreaming.agentforge.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

/**
 * Represents a stream production session.
 * Stores all configuration, status, and metadata for a single stream.
 */
@Entity
@Table(name = "streams")
@Data
@NoArgsConstructor
public class StreamSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // --- Identity ---
    @Column(nullable = false)
    private String name;

    private String description;

    private String purpose;

    private String category;

    // --- Platform ---
    private String targetPlatform;      // e.g. YOUTUBE, TWITCH

    private String targetAudience;

    // --- Duration & Schedule ---
    private Integer durationMinutes;

    private LocalDateTime scheduledStart;

    private String timezone;

    private Boolean recurring = false;

    // --- Visual ---
    private String visualTheme;

    private String artStyle;

    private String characterDescription;

    private String backgroundDescription;

    private String colourPalette;

    private String aspectRatio;         // e.g. 16:9

    private Integer resolutionWidth;

    private Integer resolutionHeight;

    private Integer frameRate;          // e.g. 30, 60

    // --- Audio ---
    private String musicGenre;

    private String musicMood;

    private String ambienceDescription;

    private Boolean audioLooping = true;

    // --- Technical ---
    private String videoCodec;          // e.g. H264

    private String audioCodec;          // e.g. AAC

    private Integer videoBitrateKbps;

    private Integer audioBitrateKbps;

    private Integer keyframeIntervalSec;

    // --- Status & Exact Scheduling ---
    @Enumerated(EnumType.STRING)
    private ProductionStatus status = ProductionStatus.NOT_STARTED;

    @Enumerated(EnumType.STRING)
    private PublishMode publishMode = PublishMode.PREMIERE;

    private Boolean exactTimeLock = true;

    private String assembledVideoPath;

    private String metadataBundlePath;

    private LocalDateTime triggeredAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public enum PublishMode {
        LIVE,
        PREMIERE,
        UPLOAD
    }

    public enum ProductionStatus {
        NOT_STARTED,
        AWAITING_INFORMATION,
        PLANNED,
        IN_PROGRESS,
        AWAITING_APPROVAL,
        SCHEDULED,
        LIVE,
        COMPLETED,
        FAILED,
        CANCELLED
    }
}

package com.aistreaming.agentforge.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

/**
 * Tracks a single production pipeline stage for a stream session.
 * Each stage has an independent status so the pipeline can resume from failures.
 */
@Entity
@Table(name = "pipeline_stages")
@Data
@NoArgsConstructor
public class PipelineStage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stream_id", nullable = false)
    private StreamSession stream;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StageName stageName;

    @Enumerated(EnumType.STRING)
    private StreamSession.ProductionStatus status = StreamSession.ProductionStatus.NOT_STARTED;

    private String assignedAgent;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    private Integer retryCount = 0;

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public enum StageName {
        REQUIREMENTS,
        PLANNING,
        ASSET_PREPARATION,
        ANIMATION_AUDIO,
        VIDEO_ASSEMBLY,
        QUALITY_ASSURANCE,
        USER_APPROVAL,
        STREAM_CONFIGURATION,
        BROADCASTING,
        MONITORING
    }
}

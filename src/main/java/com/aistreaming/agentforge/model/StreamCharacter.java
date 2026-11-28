package com.aistreaming.agentforge.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * StreamCharacter — defines a reusable character that can appear in any stream.
 *
 * Characters are independent of scenes — the same character can be placed
 * in any scene profile. Multiple characters can appear in one stream (group study).
 *
 * This model supports the future members-only group study streams with
 * multiple characters studying together.
 */
@Entity
@Table(name = "characters")
@Data
@NoArgsConstructor
public class StreamCharacter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String characterId;        // e.g. "homeboy-main", "study-girl-01"

    @Column(nullable = false)
    private String displayName;        // e.g. "Home Boy", "Study Girl"

    @Enumerated(EnumType.STRING)
    private Gender gender;

    // --- Appearance ---
    private String hairStyle;
    private String hairColour;
    private String outfit;
    private String accessories;        // e.g. "over-ear headphones, wristwatch"
    private String artStyle;           // e.g. "anime-2d-lofi"

    // --- Assets ---
    private String referenceImagePath; // primary reference
    private String spriteSheetPath;    // animation frames (Phase 5)
    private String thumbnailAssetPath; // cropped for thumbnails

    // --- Personality / role ---
    private String studyPersonality;   // e.g. "deeply focused, calm, cozy"
    @Column(columnDefinition = "TEXT")
    private String animationBehaviours; // JSON: list of animation actions this char performs

    // --- Access level ---
    @Enumerated(EnumType.STRING)
    private AccessLevel accessLevel;   // PUBLIC or MEMBERS_ONLY

    private boolean enabled = true;

    // --- Relatability markers ---
    @Column(columnDefinition = "TEXT")
    private String relatabilityTags;   // JSON: ["headphones", "home comfort", "coffee", "notebook"]

    public enum Gender { MALE, FEMALE, NEUTRAL }

    public enum AccessLevel {
        PUBLIC,         // appears in all streams
        MEMBERS_ONLY    // appears only in premium group study streams
    }
}

package com.aistreaming.agentforge.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A SceneProfile defines the complete visual and audio environment
 * for a specific time-of-day or seasonal context.
 *
 * The system selects the correct scene automatically based on the
 * real-world time and season at the moment the stream starts.
 */
@Entity
@Table(name = "scene_profiles")
@Data
@NoArgsConstructor
public class SceneProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String profileId;           // e.g. "night-rain", "day-spring"

    @Column(nullable = false)
    private String displayName;         // e.g. "Late Night Rainy Study"

    @Column(columnDefinition = "TEXT")
    private String description;

    // --- Time window this profile applies to ---
    private int activeFromHour;         // 0-23 (inclusive)
    private int activeToHour;           // 0-23 (exclusive)

    // --- Season (optional — null means applies to all seasons) ---
    @Enumerated(EnumType.STRING)
    private Season season;

    // --- Visual settings ---
    private String backgroundAsset;     // path to background image/video
    private String colourPalettePrimary;
    private String colourPaletteSecondary;
    private String lightingDescription;
    private String weatherEffect;       // "rain", "cherry_blossom", "none"
    private String ambientSkyCondition; // "night_city", "spring_day", "golden_hour"

    // --- Audio settings ---
    private String musicMood;           // e.g. "cozy-night", "spring-uplifting"
    private String ambienceTrack;       // e.g. "rain", "birds_and_breeze"
    private int musicAmbienceMixPercent; // 0-100, music percentage

    // --- Title/thumbnail metadata ---
    private String streamTitleTemplate; // e.g. "Study With Me — {duration}h Rainy Night 🌧️"
    private String thumbnailTheme;

    @Column(columnDefinition = "TEXT")
    private String hashtagsJson;        // JSON array of hashtags for this scene

    private boolean enabled = true;

    public enum Season {
        SPRING, SUMMER, AUTUMN, WINTER, ANY
    }
}

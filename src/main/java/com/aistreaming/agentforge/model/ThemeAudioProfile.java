package com.aistreaming.agentforge.model;

import java.util.List;

/**
 * Situation-aware audio profile defining BPM, instrumentation, low-pass warmth,
 * percussion style, and matching scene profiles for procedural lofi synthesis.
 */
public enum ThemeAudioProfile {

    RAINY_NIGHT_STUDY(
            "Rainy Night Study",
            72, 76,
            3200,
            true,
            "cozy-night-uplifting",
            "[\"night-rain\",\"evening-golden-hour\"]",
            "Warm Rhodes electric piano, mellow sub-bass, soft dusty snare, gentle window rain + distant low thunder",
            "rain"
    ),
    LATE_NIGHT_CODING(
            "Late Night Coding",
            78, 84,
            3600,
            true,
            "focused-atmospheric",
            "[\"night-rain\",\"evening-golden-hour\"]",
            "Deeper analog synth pads, crisp minimal percussion, subtle tape hiss, focused progression",
            "tape_room"
    ),
    MORNING_COFFEE_FOCUS(
            "Morning Coffee Focus",
            75, 80,
            3800,
            true,
            "spring-morning-energetic",
            "[\"day-spring-morning\",\"day-spring\",\"day-summer-bright\"]",
            "Warm felt piano / acoustic harmonics, light morning breeze + soft bird motifs, uplifting maj7 chords",
            "morning_breeze"
    ),
    DEEP_SLEEP_AMBIENT(
            "Deep Sleep Ambient",
            60, 65,
            2200,
            false,
            "deep-calm-ambient",
            "[\"night-rain\"]",
            "Beatless evolving warm pads, soft rain/fireplace crackle, ultra-low high-frequency roll-off",
            "rain"
    );

    private final String displayName;
    private final int minBpm;
    private final int maxBpm;
    private final int lowPassCutoffHz;
    private final boolean drumsEnabled;
    private final String moodTag;
    private final String compatibleScenesJson;
    private final String instrumentationNotes;
    private final String ambienceType;

    ThemeAudioProfile(
            String displayName,
            int minBpm,
            int maxBpm,
            int lowPassCutoffHz,
            boolean drumsEnabled,
            String moodTag,
            String compatibleScenesJson,
            String instrumentationNotes,
            String ambienceType
    ) {
        this.displayName = displayName;
        this.minBpm = minBpm;
        this.maxBpm = maxBpm;
        this.lowPassCutoffHz = lowPassCutoffHz;
        this.drumsEnabled = drumsEnabled;
        this.moodTag = moodTag;
        this.compatibleScenesJson = compatibleScenesJson;
        this.instrumentationNotes = instrumentationNotes;
        this.ambienceType = ambienceType;
    }

    public String getDisplayName() { return displayName; }
    public int getMinBpm() { return minBpm; }
    public int getMaxBpm() { return maxBpm; }
    public int getLowPassCutoffHz() { return lowPassCutoffHz; }
    public boolean isDrumsEnabled() { return drumsEnabled; }
    public String getMoodTag() { return moodTag; }
    public String getCompatibleScenesJson() { return compatibleScenesJson; }
    public String getInstrumentationNotes() { return instrumentationNotes; }
    public String getAmbienceType() { return ambienceType; }

    public int pickBpm(int seed) {
        int span = Math.max(1, maxBpm - minBpm + 1);
        return minBpm + Math.floorMod(seed, span);
    }

    /**
     * Resolves the best matching audio theme for a time-aware scene profile ID.
     */
    public static ThemeAudioProfile forSceneProfile(String sceneProfileId) {
        if (sceneProfileId == null) return RAINY_NIGHT_STUDY;
        return switch (sceneProfileId) {
            case "day-spring-morning", "day-spring", "day-summer-bright" -> MORNING_COFFEE_FOCUS;
            case "evening-golden-hour" -> LATE_NIGHT_CODING;
            default -> RAINY_NIGHT_STUDY;
        };
    }

    public List<String> getCompatibleSceneList() {
        String cleaned = compatibleScenesJson.replaceAll("[\\[\\]\"]", "");
        return List.of(cleaned.split(","));
    }
}

package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.model.SceneProfile;
import com.aistreaming.agentforge.model.SceneProfile.Season;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.Month;

/**
 * TimeAwareSceneSelector
 *
 * Automatically selects the correct visual scene and audio environment
 * based on the real-world time and season at the moment a stream starts.
 *
 * This ensures the stream never contradicts the viewer's reality:
 *   - Daytime viewer → sees spring cherry blossom study scene
 *   - Night-time viewer → sees rainy night city study scene
 *
 * Scene windows (IST / local time, configurable):
 *   NIGHT  : 20:00 → 06:00  → Rainy Night Scene
 *   MORNING: 06:00 → 11:00  → Spring Morning Scene
 *   DAY    : 11:00 → 17:00  → Spring Day Scene
 *   EVENING: 17:00 → 20:00  → Golden Hour / Dusk Scene
 */
@Service
public class TimeAwareSceneSelector {

    private static final Logger log = LoggerFactory.getLogger(TimeAwareSceneSelector.class);

    public enum TimeOfDay {
        MORNING,    // 06:00 – 10:59
        DAY,        // 11:00 – 16:59
        EVENING,    // 17:00 – 19:59
        NIGHT       // 20:00 – 05:59
    }

    /**
     * Determine the correct scene profile ID for a given moment in time.
     * The returned ID maps to a SceneProfile stored in the database.
     */
    public String selectSceneProfileId(LocalDateTime dateTime) {
        TimeOfDay timeOfDay = classifyTimeOfDay(dateTime);
        Season season = classifySeason(dateTime);

        String profileId = resolveProfile(timeOfDay, season);

        log.info("[SceneSelector] Time: {} | Period: {} | Season: {} → Profile: '{}'",
                dateTime.toLocalTime(), timeOfDay, season, profileId);

        return profileId;
    }

    /**
     * Select a scene for the current moment.
     */
    public String selectSceneProfileIdNow() {
        return selectSceneProfileId(LocalDateTime.now());
    }

    /**
     * Map time of day to a scene profile ID.
     */
    private String resolveProfile(TimeOfDay timeOfDay, Season season) {
        return switch (timeOfDay) {
            case NIGHT   -> "night-rain";
            case MORNING -> "day-spring-morning";
            case DAY     -> switch (season) {
                case WINTER -> "day-winter-snow";
                case SUMMER -> "day-summer-bright";
                default     -> "day-spring";   // spring / autumn → cherry blossom
            };
            case EVENING -> "evening-golden-hour";
        };
    }

    /**
     * Classify the time of day from a LocalDateTime.
     */
    public TimeOfDay classifyTimeOfDay(LocalDateTime dateTime) {
        int hour = dateTime.getHour();
        if (hour >= 6 && hour < 11)  return TimeOfDay.MORNING;
        if (hour >= 11 && hour < 17) return TimeOfDay.DAY;
        if (hour >= 17 && hour < 20) return TimeOfDay.EVENING;
        return TimeOfDay.NIGHT;  // 20:00 – 05:59
    }

    /**
     * Classify the meteorological season from month.
     * Uses Northern Hemisphere seasons (matches India / most of the global audience).
     */
    public Season classifySeason(LocalDateTime dateTime) {
        Month month = dateTime.getMonth();
        return switch (month) {
            case MARCH, APRIL, MAY          -> Season.SPRING;
            case JUNE, JULY, AUGUST         -> Season.SUMMER;
            case SEPTEMBER, OCTOBER, NOVEMBER -> Season.AUTUMN;
            case DECEMBER, JANUARY, FEBRUARY  -> Season.WINTER;
        };
    }

    /**
     * Human-readable description of the selected scene for logs and UI.
     */
    public String describeSelection(LocalDateTime dateTime) {
        TimeOfDay tod = classifyTimeOfDay(dateTime);
        Season season = classifySeason(dateTime);
        String profileId = resolveProfile(tod, season);

        return String.format(
            "Time: %02d:%02d | Period: %s | Season: %s | Scene: %s",
            dateTime.getHour(), dateTime.getMinute(), tod, season, profileId
        );
    }
}

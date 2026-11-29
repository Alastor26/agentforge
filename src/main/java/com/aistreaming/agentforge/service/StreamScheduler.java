package com.aistreaming.agentforge.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * StreamScheduler
 *
 * Determines the optimal time to publish or go live based on:
 * - Peak viewership data for lofi / study channels
 * - Day-of-week performance patterns
 * - Time zone of target audience
 *
 * Data-backed peak windows (lofi study niche):
 *   PRIME TIME : 17:00 – 22:00 local (after-school + late-night grind)
 *   SECONDARY  : 09:00 – 12:00 local (morning study sessions)
 *   BEST DAYS  : Sunday, Monday, Tuesday, Wednesday, Saturday
 *   AVOID      : Thursday night, Friday night (social hours — viewership drops)
 *
 * Upload strategy for pre-recorded mixes:
 *   Upload 2-3 hours BEFORE peak so YouTube indexes and recommends it
 *   into feeds right as the 17:00–22:00 wave begins.
 *   Ideal upload window: 14:00 – 15:00 (2 hours before 17:00 prime time)
 */
@Service
public class StreamScheduler {

    private static final Logger log = LoggerFactory.getLogger(StreamScheduler.class);

    // IST is the user's timezone (India Standard Time = UTC+5:30)
    public static final ZoneId DEFAULT_TIMEZONE = ZoneId.of("Asia/Kolkata");

    // Peak viewing hours (local to audience)
    private static final int PRIME_START = 17;  // 5 PM
    private static final int PRIME_END   = 22;  // 10 PM
    private static final int MORNING_START = 9;
    private static final int MORNING_END   = 12;

    // Best days for lofi study content
    private static final List<DayOfWeek> BEST_DAYS = List.of(
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.SATURDAY
    );

    private static final List<DayOfWeek> AVOID_DAYS = List.of(
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY
    );

    /**
     * Honors an explicit user-requested target time verbatim (no nudging) when {@code respectExactTime}
     * is true; falls back to {@link #recommendGoLiveTime(LocalDateTime)} only when no exact time was given.
     */
    public LocalDateTime resolveExactOrRecommendedStart(LocalDateTime explicitTargetTime, boolean respectExactTime) {
        if (explicitTargetTime != null && respectExactTime) {
            log.info("[Scheduler] Locking EXACT user-requested execution time: {}",
                    explicitTargetTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            return explicitTargetTime;
        }
        return recommendGoLiveTime(explicitTargetTime != null ? explicitTargetTime : LocalDateTime.now());
    }

    /**
     * Calculate the recommended go-live time for a stream.
     * Returns a LocalDateTime adjusted to hit the 5 PM prime wave.
     *
     * @param requestedStart the user's preferred start time (or now)
     * @return adjusted optimal start time
     */
    public LocalDateTime recommendGoLiveTime(LocalDateTime requestedStart) {
        LocalDateTime adjusted = requestedStart;

        // If it's a low-traffic day, nudge forward until we hit a strong study day
        while (AVOID_DAYS.contains(adjusted.getDayOfWeek())) {
            log.info("[Scheduler] {} is a low-traffic day — nudging to next day",
                    adjusted.getDayOfWeek());
            adjusted = adjusted.plusDays(1);
        }

        // If the hour is outside prime time, set to prime time start
        int hour = adjusted.getHour();
        if (hour < MORNING_START || (hour >= MORNING_END && hour < PRIME_START)) {
            adjusted = adjusted.withHour(PRIME_START).withMinute(0).withSecond(0);
        }

        log.info("[Scheduler] Recommended go-live: {}",
                adjusted.format(DateTimeFormatter.ofPattern("EEEE dd-MMM HH:mm")));
        return adjusted;
    }

    /**
     * Calculate when to upload a pre-recorded video so YouTube
     * indexes it in time for the 17:00 prime wave.
     * Recommended: 2.5 hours before prime time = 14:30.
     */
    public LocalDateTime recommendUploadTime(LocalDateTime streamDate) {
        return streamDate
                .withHour(14)
                .withMinute(30)
                .withSecond(0);
    }

    /**
     * Assess the quality of a proposed stream time.
     * Returns a human-readable rating and explanation.
     */
    public ScheduleAssessment assess(LocalDateTime proposedTime) {
        DayOfWeek day = proposedTime.getDayOfWeek();
        int hour = proposedTime.getHour();

        boolean isPrimeDay  = BEST_DAYS.contains(day);
        boolean isAvoidDay  = AVOID_DAYS.contains(day);
        boolean isPrimeHour = hour >= PRIME_START && hour < PRIME_END;
        boolean isMorning   = hour >= MORNING_START && hour < MORNING_END;

        String rating;
        String reason;

        if (isPrimeDay && isPrimeHour) {
            rating = "EXCELLENT";
            reason = day + " evening hits the after-school rush and late-night grind simultaneously.";
        } else if (isPrimeDay && isMorning) {
            rating = "GOOD";
            reason = day + " morning — solid secondary window, catches morning study sessions.";
        } else if (isAvoidDay && isPrimeHour) {
            rating = "AVERAGE";
            reason = day + " evening — some traffic but social hours reduce study viewership.";
        } else if (isAvoidDay) {
            rating = "POOR";
            reason = day + " — historically lowest traffic for study content. Consider rescheduling.";
        } else {
            rating = "MODERATE";
            reason = "Outside peak windows. Upload earlier and let YouTube index before the 5 PM wave.";
        }

        return new ScheduleAssessment(rating, reason, proposedTime, isPrimeDay, isPrimeHour);
    }

    /**
     * Generate a weekly consistent schedule.
     * Best days at prime time for maximum algorithmic momentum.
     */
    public List<String> recommendWeeklySchedule() {
        return List.of(
            "Sunday    — 17:00 IST  (prime — start of study week prep)",
            "Monday    — 17:00 IST  (prime — first weekday grind)",
            "Tuesday   — 17:00 IST  (prime — mid-week momentum)",
            "Wednesday — 17:00 IST  (prime — hump day push)",
            "Saturday  — 10:00 IST  (morning — weekend deep work)"
        );
    }

    public record ScheduleAssessment(
        String rating,
        String reason,
        LocalDateTime proposedTime,
        boolean isPrimeDay,
        boolean isPrimeHour
    ) {}
}

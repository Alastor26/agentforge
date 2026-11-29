package com.aistreaming.agentforge.service;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StreamTitleAndSchedulerTest {

    private final StreamTitleGenerator titleGenerator = new StreamTitleGenerator();
    private final StreamScheduler scheduler = new StreamScheduler();

    @Test
    void generatesSceneSpecificTitlesAndHashtags() {
        String nightTitle = titleGenerator.generateTitle("night-rain", 120);
        assertTrue(nightTitle.contains("2-Hour"));
        assertTrue(nightTitle.toLowerCase().contains("rain"));

        String springTitle = titleGenerator.generateTitle("day-spring", 120);
        assertTrue(springTitle.contains("2-Hour"));
        assertTrue(springTitle.toLowerCase().contains("spring"));

        List<String> nightTags = titleGenerator.getHashtags("night-rain");
        assertTrue(nightTags.contains("#lofirain"));
        List<String> springTags = titleGenerator.getHashtags("day-spring");
        assertTrue(springTags.contains("#cherryblossomlofi"));
    }

    @Test
    void assessesPrimeAndAvoidDaysAccurately() {
        LocalDateTime sundayPrime = LocalDateTime.of(2026, 11, 29, 18, 0);
        assertEquals(DayOfWeek.SUNDAY, sundayPrime.getDayOfWeek());
        StreamScheduler.ScheduleAssessment primeAssessment = scheduler.assess(sundayPrime);
        assertEquals("EXCELLENT", primeAssessment.rating());
        assertTrue(primeAssessment.isPrimeDay());
        assertTrue(primeAssessment.isPrimeHour());

        LocalDateTime fridayAfternoon = LocalDateTime.of(2026, 11, 27, 14, 0);
        assertEquals(DayOfWeek.FRIDAY, fridayAfternoon.getDayOfWeek());
        StreamScheduler.ScheduleAssessment poorAssessment = scheduler.assess(fridayAfternoon);
        assertEquals("POOR", poorAssessment.rating());
    }

    @Test
    void nudgesAvoidDayToPrimeSlot() {
        LocalDateTime thursday = LocalDateTime.of(2026, 11, 26, 13, 0);
        LocalDateTime recommended = scheduler.recommendGoLiveTime(thursday);
        assertEquals(DayOfWeek.SATURDAY, recommended.getDayOfWeek());
        assertEquals(17, recommended.getHour());
    }

    @Test
    void respectsExactRequestedTimeWhenLockEnabled() {
        LocalDateTime exactThursday = LocalDateTime.of(2026, 11, 26, 13, 45);
        LocalDateTime resolved = scheduler.resolveExactOrRecommendedStart(exactThursday, true);
        assertEquals(exactThursday, resolved);
    }
}

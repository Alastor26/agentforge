package com.aistreaming.agentforge.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeAwareSceneSelectorTest {

    private final TimeAwareSceneSelector selector = new TimeAwareSceneSelector();

    @Test
    void selectsRainyNightAtNight() {
        assertEquals("night-rain", selector.selectSceneProfileId(LocalDateTime.of(2026, 4, 10, 22, 30)));
        assertEquals("night-rain", selector.selectSceneProfileId(LocalDateTime.of(2026, 4, 11, 2, 0)));
    }

    @Test
    void selectsSpringMorningInMorning() {
        assertEquals("day-spring-morning", selector.selectSceneProfileId(LocalDateTime.of(2026, 4, 10, 8, 15)));
    }

    @Test
    void selectsSpringDayInSpringAfternoon() {
        assertEquals("day-spring", selector.selectSceneProfileId(LocalDateTime.of(2026, 4, 10, 14, 0)));
    }

    @Test
    void selectsSummerDayInSummerAfternoon() {
        assertEquals("day-summer-bright", selector.selectSceneProfileId(LocalDateTime.of(2026, 7, 15, 14, 0)));
    }

    @Test
    void selectsGoldenHourInEvening() {
        assertEquals("evening-golden-hour", selector.selectSceneProfileId(LocalDateTime.of(2026, 4, 10, 18, 0)));
    }
}

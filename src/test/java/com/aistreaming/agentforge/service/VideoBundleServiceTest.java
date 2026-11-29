package com.aistreaming.agentforge.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the bundle folder naming rules.
 *
 * <p>The folder name is the video's title plus its publish time, so the slug must
 * be filesystem-safe on Windows: no emoji, no punctuation, no trailing dashes.
 */
class VideoBundleServiceTest {

    @Test
    void slugifyStripsEmojiAndSpaces() {
        assertEquals(
                "study-with-me-for-5-minutes",
                VideoBundleService.slugify("Study with me for 5 minutes \uD83C\uDF27\uFE0F", 70)
        );
    }

    @Test
    void slugifyCollapsesPunctuationAndCase() {
        assertEquals(
                "pov-you-finally-sit-down-and-study",
                VideoBundleService.slugify("POV: you finally sit down... and study!", 70)
        );
    }

    @Test
    void slugifyNeverLeavesTrailingDash() {
        String slug = VideoBundleService.slugify("a very long study title that keeps going", 20);
        assertTrue(slug.length() <= 20, "slug should respect max length: " + slug);
        assertFalse(slug.endsWith("-"), "slug must not end with a dash: " + slug);
    }

    @Test
    void slugifyFallsBackWhenNothingRemains() {
        assertEquals("video", VideoBundleService.slugify("\uD83C\uDF27\uFE0F\uD83C\uDF27\uFE0F", 70));
        assertEquals("video", VideoBundleService.slugify("", 70));
        assertEquals("video", VideoBundleService.slugify(null, 70));
    }

    @Test
    void slugifyKeepsNumbersForDurationTitles() {
        assertEquals("2-hour-lofi-night-session", VideoBundleService.slugify("2-Hour lofi night session", 70));
    }
}

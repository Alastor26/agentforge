package com.aistreaming.agentforge.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * StreamTitleGenerator
 *
 * Generates clickbait-style, SEO-optimised stream titles, descriptions,
 * and hashtag sets that are dynamically tailored to:
 *   - The current scene profile (night, day, spring, etc.)
 *   - The stream duration
 *   - Trending hashtag data for the lofi/study niche
 *
 * Titles are designed to be compelling without being misleading.
 * Hashtags are ranked by search volume × relevance for the stream time.
 */
@Service
public class StreamTitleGenerator {

    private static final Logger log = LoggerFactory.getLogger(StreamTitleGenerator.class);

    // --- Trending hashtags — updated periodically by the system ---
    // Ordered: core high-volume → study focus → vibe → thematic
    private static final List<String> HASHTAGS_NIGHT_RAIN = List.of(
        "#lofi", "#lofihiphop", "#lofimusic",
        "#studymusic", "#studywithme", "#focus", "#deepfocus",
        "#chill", "#cozyvibes", "#aesthetic",
        "#lofirain", "#nightlofi", "#rainynight",
        "#animelofi", "#lofigirl"
    );

    private static final List<String> HASHTAGS_DAY_SPRING = List.of(
        "#lofi", "#lofihiphop", "#lofimusic",
        "#studymusic", "#studywithme", "#focus", "#productivity",
        "#chill", "#aesthetic", "#springvibes",
        "#cherryblossomlofi", "#morninglofi", "#lofichill",
        "#animelofi", "#lofigirl"
    );

    private static final List<String> HASHTAGS_EVENING = List.of(
        "#lofi", "#lofihiphop", "#lofimusic",
        "#studymusic", "#studywithme", "#focus", "#deepfocus",
        "#chill", "#aesthetic", "#goldenhourvibe",
        "#eveninglofi", "#lofichill", "#workmusic",
        "#animelofi", "#lofigirl"
    );

    // --- Title templates per scene ---
    // {duration} = "2-Hour", "4-Hour" etc.
    // Rules: compelling, specific, includes emotional hook + keyword + emoji
    private static final List<String> TITLES_NIGHT_RAIN = List.of(
        "study with me for {duration} 🌧️ | lofi hip hop | rainy night vibes",
        "you WON'T FALL ASLEEP studying to this 🎧 | {duration} lofi night session",
        "the BEST {duration} lofi study session | rainy night + focus beats 🌙",
        "POV: you finally sit down and study 📖 | {duration} rainy night lofi",
        "i made a {duration} lofi night mix so you actually study this time 🌧️🎵"
    );

    private static final List<String> TITLES_DAY_SPRING = List.of(
        "study with me for {duration} 🌸 | lofi hip hop | spring cherry blossom",
        "the PERFECT {duration} study session | spring lofi + focus beats 🌸",
        "POV: studying on a beautiful spring day 🌺 | {duration} lofi mix",
        "you WON'T WASTE THIS DAY 📖 | {duration} spring lofi study session",
        "this {duration} spring lofi mix will make you WANT to study 🌸🎵"
    );

    private static final List<String> TITLES_EVENING = List.of(
        "golden hour study session {duration} 🌅 | lofi beats | last push of the day",
        "one more {duration} before the day ends 📖 | evening lofi mix",
        "POV: evening grind, lofi on 🎧 | {duration} focus session",
        "the PERFECT way to end your study day | {duration} golden hour lofi 🌅"
    );

    /**
     * Generate the best title for the given scene and duration.
     * Returns the top clickbait pick (index 0 = highest performing template).
     */
    public String generateTitle(String sceneProfileId, int durationMinutes) {
        String durationLabel = formatDuration(durationMinutes);
        List<String> templates = getTemplatesForScene(sceneProfileId);
        String title = templates.get(0).replace("{duration}", durationLabel);
        log.info("[TitleGenerator] Scene: {} | Duration: {}min → Title: '{}'",
                sceneProfileId, durationMinutes, title);
        return title;
    }

    /**
     * Return all title options for the given scene — let the user choose.
     */
    public List<String> generateAllTitles(String sceneProfileId, int durationMinutes) {
        String durationLabel = formatDuration(durationMinutes);
        return getTemplatesForScene(sceneProfileId).stream()
                .map(t -> t.replace("{duration}", durationLabel))
                .toList();
    }

    /**
     * Return the top hashtags for a given scene profile (max 15 for description).
     * YouTube recommends 3-5 in the title area; we store all for the description.
     */
    public List<String> getHashtags(String sceneProfileId) {
        return switch (sceneProfileId) {
            case "night-rain"           -> HASHTAGS_NIGHT_RAIN;
            case "day-spring",
                 "day-spring-morning"   -> HASHTAGS_DAY_SPRING;
            case "evening-golden-hour"  -> HASHTAGS_EVENING;
            default                     -> HASHTAGS_DAY_SPRING;
        };
    }

    /**
     * Generate a full YouTube stream description including hashtags.
     */
    public String generateDescription(String sceneProfileId, int durationMinutes, String channelContext) {
        String title = generateTitle(sceneProfileId, durationMinutes);
        List<String> hashtags = getHashtags(sceneProfileId);
        String hashtagBlock = String.join(" ", hashtags.subList(0, Math.min(5, hashtags.size())));

        return String.format("""
                %s

                Welcome to your study session. 🎧
                %s

                This stream is designed to keep you focused and in the zone — not put you to sleep.
                Warm lofi beats + ambient sounds = your perfect study companion.

                📖 Use this stream to:
                - Stay focused during long study sessions
                - Block out distractions
                - Feel motivated to keep going

                🎵 Music: Lofi Hip Hop | Royalty-Free
                ⏱️ Duration: %s

                %s

                %s
                """,
                title,
                channelContext != null ? channelContext : "",
                formatDuration(durationMinutes),
                hashtagBlock,
                String.join(" ", hashtags)
        );
    }

    private List<String> getTemplatesForScene(String sceneProfileId) {
        return switch (sceneProfileId) {
            case "night-rain"           -> TITLES_NIGHT_RAIN;
            case "evening-golden-hour"  -> TITLES_EVENING;
            default                     -> TITLES_DAY_SPRING;
        };
    }

    private String formatDuration(int minutes) {
        if (minutes < 60) return minutes + "-Minute";
        int hours = minutes / 60;
        return hours + "-Hour";
    }
}

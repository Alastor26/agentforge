package com.aistreaming.agentforge.config;

import com.aistreaming.agentforge.model.SceneProfile;
import com.aistreaming.agentforge.model.SceneProfile.Season;
import com.aistreaming.agentforge.model.StreamCharacter;
import com.aistreaming.agentforge.model.StreamCharacter.AccessLevel;
import com.aistreaming.agentforge.model.StreamCharacter.Gender;
import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.pipeline.ProductionPipelineService;
import com.aistreaming.agentforge.repository.SceneProfileRepository;
import com.aistreaming.agentforge.repository.StreamCharacterRepository;
import com.aistreaming.agentforge.repository.StreamSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Seeds default time-aware {@link SceneProfile} entries, the primary {@code Home Boy}
 * character, and the initial 2-hour YouTube study stream configuration into SQLite if empty.
 */
@Component
public class SeedDataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedDataInitializer.class);

    private final SceneProfileRepository sceneRepository;
    private final StreamCharacterRepository characterRepository;
    private final StreamSessionRepository streamRepository;
    private final ProductionPipelineService pipelineService;

    public SeedDataInitializer(
            SceneProfileRepository sceneRepository,
            StreamCharacterRepository characterRepository,
            StreamSessionRepository streamRepository,
            ProductionPipelineService pipelineService
    ) {
        this.sceneRepository = sceneRepository;
        this.characterRepository = characterRepository;
        this.streamRepository = streamRepository;
        this.pipelineService = pipelineService;
    }

    @Override
    public void run(String... args) {
        seedScenes();
        seedCharacters();
        seedDefaultStream();
    }

    private void seedScenes() {
        List<SceneProfile> defaults = List.of(
                buildScene("night-rain", "Late Night Rainy Study", 20, 6, Season.ANY,
                        "assets/backgrounds/night_rain_study.png", "#D4883A", "#1A2A4A",
                        "Warm amber desk lamp vs cool blue rainy night exterior",
                        "rain", "night_city", "cozy-night-uplifting", "rain", 70,
                        "study with me for {duration} 🌧️ | lofi hip hop | rainy night vibes",
                        "dark blue / amber — rain window — warm lamp glow"),
                buildScene("day-spring-morning", "Spring Morning Study", 6, 11, Season.SPRING,
                        "assets/backgrounds/spring_morning_study.png", "#FFD580", "#B5D8F7",
                        "Soft golden morning sunlight through window",
                        "cherry_blossom", "spring_morning", "spring-morning-energetic", "birds_and_breeze", 70,
                        "morning study session {duration} 🌸 | lofi beats | cherry blossom vibes",
                        "soft pink / white / sky blue — cherry blossoms — morning light"),
                buildScene("day-spring", "Spring Afternoon Study", 11, 17, Season.SPRING,
                        "assets/backgrounds/spring_day_study.png", "#FFB6C1", "#A8D8EA",
                        "Bright natural daylight, cherry blossom petals outside",
                        "cherry_blossom", "spring_day", "spring-uplifting", "gentle_wind", 70,
                        "study with me for {duration} 🌸 | lofi hip hop | spring cherry blossom",
                        "pink blossom / sky blue / white — bright cheerful"),
                buildScene("day-summer-bright", "Summer Study Session", 11, 17, Season.SUMMER,
                        "assets/backgrounds/summer_day_study.png", "#FFD700", "#87CEEB",
                        "Warm bright summer sunlight through window",
                        "sunlight_rays", "summer_day", "summer-upbeat-focus", "summer_breeze", 75,
                        "summer study session {duration} ☀️ | lofi beats | stay focused",
                        "golden yellow / sky blue — summer bright"),
                buildScene("evening-golden-hour", "Golden Hour Study Session", 17, 20, Season.ANY,
                        "assets/backgrounds/golden_hour_study.png", "#FF8C00", "#4A4A8A",
                        "Rich golden amber dusk light fading into twilight",
                        "golden_dust", "golden_hour", "evening-determined-lofi", "distant_city_evening", 70,
                        "golden hour study session {duration} 🌅 | lofi beats | last push of the day",
                        "orange gold / purple dusk — sunset silhouette")
        );

        int created = 0;
        for (SceneProfile profile : defaults) {
            if (sceneRepository.findByProfileId(profile.getProfileId()).isEmpty()) {
                sceneRepository.save(profile);
                created++;
            }
        }
        if (created > 0) {
            log.info("[SeedData] Seeded {} time-aware SceneProfile configurations.", created);
        }
    }

    private void seedCharacters() {
        if (characterRepository.findByCharacterId("homeboy-main").isEmpty()) {
            StreamCharacter homeBoy = new StreamCharacter();
            homeBoy.setCharacterId("homeboy-main");
            homeBoy.setDisplayName("Home Boy");
            homeBoy.setGender(Gender.MALE);
            homeBoy.setHairStyle("dark messy hair");
            homeBoy.setHairColour("#1F1F24");
            homeBoy.setOutfit("cozy navy sweatshirt");
            homeBoy.setAccessories("over-ear headphones, wristwatch, pen, steaming mug");
            homeBoy.setArtStyle("anime-2d-lofi");
            homeBoy.setReferenceImagePath("assets/characters/reference_main_character.jpg");
            homeBoy.setThumbnailAssetPath("assets/characters/homeboy_channel_logo.jpg");
            homeBoy.setStudyPersonality("cozy, calm, intensely focused — home comfort zone");
            homeBoy.setAnimationBehaviours("[\"blinking\",\"breathing\",\"writing\",\"head_subtle_movement\",\"page_turn\",\"sip_from_mug\",\"posture_adjust\"]");
            homeBoy.setAccessLevel(AccessLevel.PUBLIC);
            homeBoy.setRelatabilityTags("[\"headphones\",\"home_comfort\",\"notebook\",\"late_night_study\"]");
            characterRepository.save(homeBoy);
            log.info("[SeedData] Seeded primary character 'Home Boy' (homeboy-main).");
        }
    }

    private void seedDefaultStream() {
        if (streamRepository.count() == 0) {
            StreamSession session = new StreamSession();
            session.setName("Study With Me — Home Boy Lofi Anime");
            session.setDescription("Time-aware 2-hour Lofi study stream inspired by Lofi Girl for channel Home Boy.");
            session.setPurpose("Focus / study stream — help viewers stay motivated and in the zone");
            session.setCategory("Study / Lo-fi / Chill");
            session.setTargetPlatform("YOUTUBE");
            session.setTargetAudience("Students, remote workers, coders, night owls");
            session.setDurationMinutes(120);
            session.setTimezone("Asia/Kolkata");
            session.setRecurring(true);
            session.setVisualTheme("Time-aware Lofi Study Corner");
            session.setArtStyle("Anime / 2D Illustrated — Lofi Girl aesthetic");
            session.setCharacterDescription("Male student (Home Boy) in navy sweatshirt with over-ear headphones");
            session.setBackgroundDescription("Cozy bedroom study desk with window adapting to real-world time & season");
            session.setAspectRatio("16:9");
            session.setResolutionWidth(1920);
            session.setResolutionHeight(1080);
            session.setFrameRate(30);
            session.setMusicGenre("Lo-fi Hip Hop");
            session.setMusicMood("Uplifting, warm, focus-enhancing — NOT sleepy");
            session.setAmbienceDescription("Scene-matched (rain at night, breeze/birds in spring day)");
            session.setVideoCodec("H264");
            session.setAudioCodec("AAC");
            session.setVideoBitrateKbps(4500);
            session.setAudioBitrateKbps(192);
            session.setKeyframeIntervalSec(2);
            pipelineService.createStreamWithPipeline(session);
        }
    }

    private SceneProfile buildScene(
            String id,
            String name,
            int fromHour,
            int toHour,
            Season season,
            String bgAsset,
            String primaryColour,
            String secondaryColour,
            String lighting,
            String weather,
            String sky,
            String musicMood,
            String ambience,
            int mixPct,
            String titleTemplate,
            String thumbnailTheme
    ) {
        SceneProfile p = new SceneProfile();
        p.setProfileId(id);
        p.setDisplayName(name);
        p.setActiveFromHour(fromHour);
        p.setActiveToHour(toHour);
        p.setSeason(season);
        p.setBackgroundAsset(bgAsset);
        p.setColourPalettePrimary(primaryColour);
        p.setColourPaletteSecondary(secondaryColour);
        p.setLightingDescription(lighting);
        p.setWeatherEffect(weather);
        p.setAmbientSkyCondition(sky);
        p.setMusicMood(musicMood);
        p.setAmbienceTrack(ambience);
        p.setMusicAmbienceMixPercent(mixPct);
        p.setStreamTitleTemplate(titleTemplate);
        p.setThumbnailTheme(thumbnailTheme);
        return p;
    }
}

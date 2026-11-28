package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.model.AudioTrack;
import com.aistreaming.agentforge.model.AudioTrack.LicenseType;
import com.aistreaming.agentforge.model.AudioTrack.TrackType;
import com.aistreaming.agentforge.repository.AudioTrackRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:file:audio_lib_test?mode=memory&cache=shared",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class AudioLibraryServiceTest {

    @Autowired
    private AudioLibraryService audioLibraryService;

    @Autowired
    private AudioTrackRepository audioTrackRepository;

    @BeforeEach
    void clean() {
        audioTrackRepository.deleteAll();
    }

    @Test
    void blocksUnsafeLicensesAndPrioritisesFavourites() {
        AudioTrack unsafeUnknown = buildTrack("Mystery Beat", LicenseType.UNKNOWN, false, "[\"night-rain\"]", 180, false, 0.9);
        AudioTrack unsafeNc = buildTrack("NonCommercial Beat", LicenseType.CREATIVE_COMMONS_BY_NC, true, "[\"night-rain\"]", 180, false, 0.95);
        AudioTrack regularSafe = buildTrack("Warm Desk Lamp", LicenseType.ROYALTY_FREE, true, "[\"night-rain\"]", 240, false, 0.70);
        AudioTrack favouriteSafe = buildTrack("Midnight Rain Coffee", LicenseType.ROYALTY_FREE, true, "[\"night-rain\"]", 240, true, 0.92);

        audioLibraryService.registerTrack(unsafeUnknown);
        audioLibraryService.registerTrack(unsafeNc);
        AudioTrack savedRegular = audioLibraryService.registerTrack(regularSafe);
        AudioTrack savedFav = audioLibraryService.registerTrack(favouriteSafe);

        assertFalse(audioLibraryService.isYouTubeSafe(unsafeUnknown));
        assertFalse(audioLibraryService.isYouTubeSafe(unsafeNc));
        assertTrue(audioLibraryService.isYouTubeSafe(savedFav));

        List<AudioTrack> recommended = audioLibraryService.recommendForScene("night-rain", 120);
        assertEquals(2, recommended.size());
        assertEquals("Midnight Rain Coffee", recommended.get(0).getTitle());
        assertEquals("Warm Desk Lamp", recommended.get(1).getTitle());

        AudioTrack used = audioLibraryService.recordUsage(savedFav.getId(), 1L);
        assertEquals(1, used.getTimesUsed());
        assertNotNull(used.getFirstUsedAt());

        AudioTrack promoted = audioLibraryService.markAsFavourite(savedRegular.getId(), 0.88);
        assertTrue(promoted.getIsFavourite());
        assertEquals(0.88, promoted.getAvgRetentionScore());
        assertEquals(8, audioLibraryService.estimateAvailableMinutes("night-rain"));
    }

    private AudioTrack buildTrack(
            String title,
            LicenseType license,
            boolean safeFlag,
            String scenes,
            int durationSec,
            boolean fav,
            double retention
    ) {
        AudioTrack t = new AudioTrack();
        t.setTitle(title);
        t.setType(TrackType.MUSIC);
        t.setGenre("lofi-hiphop");
        t.setFormat("mp3");
        t.setLicenseType(license);
        t.setYoutubeMonetizationSafe(safeFlag);
        t.setCompatibleScenes(scenes);
        t.setDurationSeconds(durationSec);
        t.setIsFavourite(fav);
        t.setAvgRetentionScore(retention);
        return t;
    }
}

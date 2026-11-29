package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.config.AgentForgeProperties;
import com.aistreaming.agentforge.model.SceneProfile;
import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.repository.SceneProfileRepository;
import com.aistreaming.agentforge.repository.StreamSessionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds the per-video YouTube delivery bundle.
 *
 * <p>Every rendered video is moved into a folder named after its title and the
 * scheduled publish date/time, and is accompanied by everything needed to upload
 * it without any further manual work:
 *
 * <pre>
 * output/&lt;title-slug&gt;_&lt;YYYY-MM-DD_HH-mm&gt;/
 *   &lt;title-slug&gt;.mp4
 *   thumbnail-1280x720.jpg
 *   thumbnail-1920x1080.jpg
 *   youtube-metadata.txt
 *   &lt;title-slug&gt;-youtube-metadata.txt   (QA-suite compatible sidecar)
 *   bundle.json
 * </pre>
 */
@Service
public class VideoBundleService {

    private static final Logger log = LoggerFactory.getLogger(VideoBundleService.class);

    private static final DateTimeFormatter FOLDER_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm");
    private static final DateTimeFormatter HUMAN_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter ISO_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static final int YT_THUMB_W = 1280;
    private static final int YT_THUMB_H = 720;
    private static final int FULL_THUMB_W = 1920;
    private static final int FULL_THUMB_H = 1080;

    private final AgentForgeProperties properties;
    private final StreamTitleGenerator titleGenerator;
    private final TimeAwareSceneSelector sceneSelector;
    private final StreamSessionRepository streamRepository;
    private final SceneProfileRepository sceneRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public VideoBundleService(
            AgentForgeProperties properties,
            StreamTitleGenerator titleGenerator,
            TimeAwareSceneSelector sceneSelector,
            StreamSessionRepository streamRepository,
            SceneProfileRepository sceneRepository
    ) {
        this.properties = properties;
        this.titleGenerator = titleGenerator;
        this.sceneSelector = sceneSelector;
        this.streamRepository = streamRepository;
        this.sceneRepository = sceneRepository;
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /**
     * Packages an already-rendered video for the given stream.
     *
     * @param streamId        stream the video belongs to
     * @param renderedVideo   the produced mp4 (it will be moved into the bundle)
     * @param durationSeconds exact duration of the rendered clip
     * @param publishTime     scheduled publish time (never nudged)
     */
    public VideoBundle createBundleForStream(
            Long streamId,
            Path renderedVideo,
            int durationSeconds,
            LocalDateTime publishTime
    ) {
        StreamSession stream = streamRepository.findById(streamId)
                .orElseThrow(() -> new IllegalArgumentException("Stream not found: " + streamId));

        LocalDateTime refTime = publishTime != null
                ? publishTime
                : (stream.getScheduledStart() != null ? stream.getScheduledStart() : LocalDateTime.now());

        String sceneId = sceneSelector.selectSceneProfileId(refTime);
        SceneProfile scene = sceneRepository.findByProfileId(sceneId)
                .orElseThrow(() -> new IllegalStateException("SceneProfile not found: " + sceneId));

        int durationMinutes = Math.max(1, (int) Math.round(durationSeconds / 60.0));

        String title = titleGenerator.generateTitle(sceneId, durationMinutes);
        List<String> titleOptions = titleGenerator.generateAllTitles(sceneId, durationMinutes);
        List<String> hashtags = titleGenerator.getHashtags(sceneId);
        String description = buildDescription(scene, durationMinutes, hashtags);

        Path workspace = Paths.get(properties.getWorkspace());
        Path bundleDir = createBundleDirectory(workspace, title, refTime);
        String slug = slugify(title, 70);

        Path videoTarget = bundleDir.resolve(slug + ".mp4");
        Path pipelineSidecar = findPipelineSidecar(renderedVideo);
        Path videoPath = moveVideo(renderedVideo, videoTarget);
        movePipelineSidecar(pipelineSidecar, bundleDir);

        Path thumb720 = bundleDir.resolve("thumbnail-1280x720.jpg");
        Path thumb1080 = bundleDir.resolve("thumbnail-1920x1080.jpg");
        Path thumbSource = resolveThumbnailSource(workspace, scene);
        boolean thumbnailsWritten = false;
        if (thumbSource != null) {
            try {
                writeThumbnail(thumbSource, thumb720, YT_THUMB_W, YT_THUMB_H);
                writeThumbnail(thumbSource, thumb1080, FULL_THUMB_W, FULL_THUMB_H);
                thumbnailsWritten = true;
            } catch (IOException ex) {
                log.warn("[VideoBundle] Thumbnail generation failed for {}: {}", thumbSource, ex.getMessage());
            }
        } else {
            log.warn("[VideoBundle] No thumbnail source found for scene {}", sceneId);
        }

        String metadataText = buildMetadataText(
                bundleDir, title, titleOptions, description, hashtags,
                scene, refTime, durationSeconds, videoPath, thumbnailsWritten
        );

        Path metadataTxt = bundleDir.resolve("youtube-metadata.txt");
        Path metadataSidecar = bundleDir.resolve(slug + "-youtube-metadata.txt");
        writeUtf8(metadataTxt, metadataText);
        writeUtf8(metadataSidecar, metadataText);

        Map<String, Object> json = buildBundleJson(
                bundleDir, stream, scene, title, titleOptions, description, hashtags,
                refTime, durationSeconds, videoPath, thumb720, thumb1080, thumbnailsWritten
        );
        Path bundleJson = bundleDir.resolve("bundle.json");
        writeJson(bundleJson, json);

        stream.setAssembledVideoPath(videoPath.toAbsolutePath().toString());
        stream.setMetadataBundlePath(bundleDir.toAbsolutePath().toString());
        streamRepository.save(stream);

        log.info("[VideoBundle] Created bundle: {}", bundleDir);
        return new VideoBundle(
                bundleDir.toAbsolutePath().toString(),
                videoPath.toAbsolutePath().toString(),
                thumbnailsWritten ? thumb720.toAbsolutePath().toString() : null,
                thumbnailsWritten ? thumb1080.toAbsolutePath().toString() : null,
                metadataTxt.toAbsolutePath().toString(),
                bundleJson.toAbsolutePath().toString(),
                title,
                titleOptions,
                description,
                hashtags,
                sceneId,
                refTime,
                durationSeconds,
                Files.exists(videoPath) ? videoPath.toFile().length() : 0L
        );
    }

    /** Lists every existing bundle, newest first. */
    public List<BundleSummary> listBundles() {
        Path output = Paths.get(properties.getOutputDir());
        if (!Files.isDirectory(output)) {
            return List.of();
        }
        List<BundleSummary> out = new ArrayList<>();
        try (var dirs = Files.list(output)) {
            dirs.filter(Files::isDirectory).forEach(dir -> {
                Path json = dir.resolve("bundle.json");
                if (!Files.exists(json)) {
                    return;
                }
                String title = dir.getFileName().toString();
                String video = null;
                long size = 0L;
                try (var files = Files.list(dir)) {
                    Path mp4 = files.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".mp4"))
                            .findFirst().orElse(null);
                    if (mp4 != null) {
                        video = mp4.toAbsolutePath().toString();
                        size = Files.size(mp4);
                    }
                } catch (IOException ignored) {
                    // listing is best-effort
                }
                out.add(new BundleSummary(
                        dir.getFileName().toString(),
                        dir.toAbsolutePath().toString(),
                        json.toAbsolutePath().toString(),
                        video,
                        title,
                        size,
                        Files.exists(dir.resolve("thumbnail-1280x720.jpg")),
                        Files.exists(dir.resolve("youtube-metadata.txt"))
                ));
            });
        } catch (IOException ex) {
            log.warn("[VideoBundle] Could not list bundles: {}", ex.getMessage());
        }
        out.sort(Comparator.comparing(BundleSummary::bundleName).reversed());
        return out;
    }

    // ------------------------------------------------------------------
    // Folder + file helpers
    // ------------------------------------------------------------------

    private Path createBundleDirectory(Path workspace, String title, LocalDateTime publishTime) {
        Path output = workspace.resolve(properties.getOutputDir());
        String folder = slugify(title, 70) + "_" + publishTime.format(FOLDER_STAMP);
        Path dir = output.resolve(folder);
        int suffix = 2;
        while (Files.exists(dir)) {
            dir = output.resolve(folder + "-" + suffix);
            suffix++;
        }
        try {
            Files.createDirectories(dir);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot create bundle directory: " + dir, ex);
        }
        return dir;
    }

    private Path moveVideo(Path renderedVideo, Path target) {
        try {
            if (renderedVideo.toAbsolutePath().normalize().equals(target.toAbsolutePath().normalize())) {
                return target;
            }
            Files.move(renderedVideo, target, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot move rendered video into bundle: " + ex.getMessage(), ex);
        }
    }

    /** The pipeline writes {@code <video>-youtube-metadata.txt} next to the render. */
    private Path findPipelineSidecar(Path renderedVideo) {
        Path parent = renderedVideo.getParent();
        if (parent == null) {
            return null;
        }
        String name = renderedVideo.getFileName().toString();
        String base = name.toLowerCase(Locale.ROOT).endsWith(".mp4")
                ? name.substring(0, name.length() - 4)
                : name;
        Path sidecar = parent.resolve(base + "-youtube-metadata.txt");
        return Files.exists(sidecar) ? sidecar : null;
    }

    private void movePipelineSidecar(Path sidecar, Path bundleDir) {
        if (sidecar == null || !Files.exists(sidecar)) {
            return;
        }
        try {
            Files.move(sidecar, bundleDir.resolve("pipeline-generated-metadata.txt"),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            log.warn("[VideoBundle] Could not relocate pipeline sidecar: {}", ex.getMessage());
        }
    }

    private Path resolveThumbnailSource(Path workspace, SceneProfile scene) {
        if (scene.getBackgroundAsset() != null && !scene.getBackgroundAsset().isBlank()) {
            Path candidate = workspace.resolve(scene.getBackgroundAsset());
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        Path layered = workspace.resolve("assets/animations/layers/" + scene.getProfileId() + "/base_room.png");
        if (Files.exists(layered)) {
            return layered;
        }
        Path fallback = workspace.resolve("assets/backgrounds/night_rain_study.jpg");
        return Files.exists(fallback) ? fallback : null;
    }

    /** Crop-to-fill resize so the thumbnail never stretches. */
    private void writeThumbnail(Path source, Path target, int width, int height) throws IOException {
        BufferedImage img = ImageIO.read(source.toFile());
        if (img == null) {
            throw new IOException("Unreadable image: " + source);
        }
        double scale = Math.max((double) width / img.getWidth(), (double) height / img.getHeight());
        int scaledW = (int) Math.round(img.getWidth() * scale);
        int scaledH = (int) Math.round(img.getHeight() * scale);

        BufferedImage scaled = new BufferedImage(scaledW, scaledH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(img, 0, 0, scaledW, scaledH, null);
        g.dispose();

        int x = Math.max(0, (scaledW - width) / 2);
        int y = Math.max(0, (scaledH - height) / 2);
        BufferedImage cropped = scaled.getSubimage(x, y, width, height);

        BufferedImage rgb = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = rgb.createGraphics();
        g2.drawImage(cropped, 0, 0, null);
        g2.dispose();

        ImageIO.write(rgb, "jpg", target.toFile());
    }

    // ------------------------------------------------------------------
    // Text generation
    // ------------------------------------------------------------------

    private String buildDescription(SceneProfile scene, int durationMinutes, List<String> hashtags) {
        String base = titleGenerator.generateDescription(
                scene.getProfileId(), durationMinutes, "Home Boy — cozy anime study sessions."
        );
        String sound = String.format(
                """
                %n🔊 Sound design: original lofi instrumental + %s
                   plus soft study-room foley — pencil writing, page turns,
                   sleeping cat purr, ceramic mug clink and a quiet sip.%n""",
                scene.getWeatherEffect() != null ? scene.getWeatherEffect() : "gentle room ambience"
        );
        String tagBlock = String.join(" ", hashtags);
        return base + sound + System.lineSeparator() + tagBlock + System.lineSeparator();
    }

    private String buildMetadataText(
            Path bundleDir,
            String title,
            List<String> titleOptions,
            String description,
            List<String> hashtags,
            SceneProfile scene,
            LocalDateTime publishTime,
            int durationSeconds,
            Path videoPath,
            boolean thumbnailsWritten
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== HOMEBODY / AGENTFORGE — YOUTUBE UPLOAD BUNDLE ===\n\n");
        sb.append("Bundle folder : ").append(bundleDir.getFileName()).append('\n');
        sb.append("Generated     : ").append(LocalDateTime.now().format(HUMAN_STAMP)).append('\n');
        sb.append("Publish at    : ").append(publishTime.format(HUMAN_STAMP))
          .append("  (exact-time lock — do not nudge)\n");
        sb.append("Scene         : ").append(scene.getProfileId()).append(" — ").append(scene.getDisplayName()).append('\n');
        sb.append("Duration      : ").append(formatDuration(durationSeconds)).append('\n');
        sb.append("Video file    : ").append(videoPath.getFileName()).append('\n');
        sb.append("Thumbnail     : ")
          .append(thumbnailsWritten ? "thumbnail-1280x720.jpg (+ 1920x1080)" : "MISSING")
          .append("\n\n");

        sb.append("--- TITLE (pick 1) ---\n");
        sb.append("1. ").append(title).append('\n');
        for (int i = 0; i < titleOptions.size(); i++) {
            String alt = titleOptions.get(i);
            if (!alt.equals(title)) {
                sb.append(i + 2).append(". ").append(alt).append('\n');
            }
        }
        sb.append('\n');

        sb.append("--- DESCRIPTION ---\n");
        sb.append(description).append('\n');

        sb.append("--- HASHTAGS ---\n");
        sb.append(String.join(" ", hashtags)).append("\n\n");

        sb.append("--- CHECKLIST ---\n");
        sb.append("[ ] Upload ").append(videoPath.getFileName()).append('\n');
        sb.append("[ ] Set thumbnail-1280x720.jpg\n");
        sb.append("[ ] Paste title + description + hashtags\n");
        sb.append("[ ] Schedule at ").append(publishTime.format(HUMAN_STAMP)).append(" exactly\n");
        sb.append("[ ] Do not let the scheduler move the publish time\n");
        return sb.toString();
    }

    private Map<String, Object> buildBundleJson(
            Path bundleDir,
            StreamSession stream,
            SceneProfile scene,
            String title,
            List<String> titleOptions,
            String description,
            List<String> hashtags,
            LocalDateTime publishTime,
            int durationSeconds,
            Path videoPath,
            Path thumb720,
            Path thumb1080,
            boolean thumbnailsWritten
    ) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("bundle", bundleDir.getFileName().toString());
        root.put("generatedAt", LocalDateTime.now().format(ISO_STAMP));
        root.put("agent", "opencode");

        Map<String, Object> youtube = new LinkedHashMap<>();
        youtube.put("title", title);
        youtube.put("titleOptions", titleOptions);
        youtube.put("description", description);
        youtube.put("hashtags", hashtags);
        youtube.put("publishAt", publishTime.format(ISO_STAMP));
        youtube.put("exactTimeLock", Boolean.TRUE.equals(stream.getExactTimeLock()));
        youtube.put("publishMode", stream.getPublishMode() != null ? stream.getPublishMode().name() : null);
        youtube.put("visibility", "PUBLIC");
        root.put("youtube", youtube);

        Map<String, Object> media = new LinkedHashMap<>();
        media.put("video", videoPath.getFileName().toString());
        media.put("videoBytes", Files.exists(videoPath) ? videoPath.toFile().length() : 0L);
        media.put("durationSeconds", durationSeconds);
        media.put("resolution", "1920x1080");
        media.put("videoCodec", "h264");
        media.put("audioCodec", "aac");
        media.put("thumbnail1280x720", thumbnailsWritten ? thumb720.getFileName().toString() : null);
        media.put("thumbnail1920x1080", thumbnailsWritten ? thumb1080.getFileName().toString() : null);
        root.put("media", media);

        Map<String, Object> sceneJson = new LinkedHashMap<>();
        sceneJson.put("profileId", scene.getProfileId());
        sceneJson.put("displayName", scene.getDisplayName());
        sceneJson.put("weatherEffect", scene.getWeatherEffect());
        sceneJson.put("ambientSkyCondition", scene.getAmbientSkyCondition());
        root.put("scene", sceneJson);

        Map<String, Object> streamJson = new LinkedHashMap<>();
        streamJson.put("id", stream.getId());
        streamJson.put("name", stream.getName());
        streamJson.put("durationMinutes", stream.getDurationMinutes());
        root.put("stream", streamJson);

        return root;
    }

    // ------------------------------------------------------------------
    // Small utilities
    // ------------------------------------------------------------------

    private void writeUtf8(Path path, String content) {
        try {
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot write " + path + ": " + ex.getMessage(), ex);
        }
    }

    private void writeJson(Path path, Map<String, Object> content) {
        try {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), content);
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot write " + path + ": " + ex.getMessage(), ex);
        }
    }

    private String formatDuration(int seconds) {
        int m = seconds / 60;
        int s = seconds % 60;
        return String.format("%d:%02d (%ds)", m, s, seconds);
    }

    /** Lowercase ASCII slug, safe for Windows paths, emoji removed. */
    static String slugify(String text, int maxLength) {
        String slug = text == null ? "" : text.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+", "")
                .replaceAll("-+$", "");
        if (slug.length() > maxLength) {
            slug = slug.substring(0, maxLength).replaceAll("-+$", "");
        }
        return slug.isBlank() ? "video" : slug;
    }

    // ------------------------------------------------------------------
    // Records
    // ------------------------------------------------------------------

    public record VideoBundle(
            String bundleDir,
            String videoPath,
            String thumbnail1280Path,
            String thumbnail1920Path,
            String metadataTextPath,
            String bundleJsonPath,
            String title,
            List<String> titleOptions,
            String description,
            List<String> hashtags,
            String sceneProfileId,
            LocalDateTime publishTime,
            int durationSeconds,
            long videoBytes
    ) {}

    public record BundleSummary(
            String bundleName,
            String bundleDir,
            String bundleJsonPath,
            String videoPath,
            String title,
            long videoBytes,
            boolean hasThumbnail,
            boolean hasMetadata
    ) {}
}

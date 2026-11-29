package com.aistreaming.agentforge.controller;

import com.aistreaming.agentforge.model.StreamSession;
import com.aistreaming.agentforge.pipeline.ProductionPipelineService;
import com.aistreaming.agentforge.repository.StreamSessionRepository;
import com.aistreaming.agentforge.service.VideoBundleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Delivers every rendered video as a self-contained YouTube upload bundle.
 *
 * <p>Endpoints:
 * <ul>
 *   <li>{@code POST /api/streams/{id}/produce-bundle} — render, QA, then package
 *       the video into {@code output/<title-slug>_<YYYY-MM-DD_HH-mm>/}.</li>
 *   <li>{@code GET  /api/bundles} — list every packaged bundle.</li>
 * </ul>
 *
 * <p>Exact-time scheduling is owned by {@code StreamController}
 * ({@code POST /api/streams/{id}/schedule}) and is intentionally not duplicated here.
 */
@RestController
@RequestMapping("/api")
public class VideoBundleController {

    private static final Logger log = LoggerFactory.getLogger(VideoBundleController.class);

    private final ProductionPipelineService pipelineService;
    private final VideoBundleService bundleService;
    private final StreamSessionRepository streamRepository;

    public VideoBundleController(
            ProductionPipelineService pipelineService,
            VideoBundleService bundleService,
            StreamSessionRepository streamRepository
    ) {
        this.pipelineService = pipelineService;
        this.bundleService = bundleService;
        this.streamRepository = streamRepository;
    }

    // ------------------------------------------------------------------
    // Produce + package
    // ------------------------------------------------------------------

    /**
     * Renders the stream (or a preview clip) and packages it into a dated bundle.
     *
     * @param preview     when true, renders a short clip instead of the full stream
     * @param seconds     preview length in seconds (ignored when preview=false)
     * @param enableTimer draw the elapsed study timer
     * @param publishTime optional ISO publish time; defaults to the stream's schedule
     */
    @PostMapping("/streams/{id}/produce-bundle")
    public ResponseEntity<Object> produceBundle(
            @PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean preview,
            @RequestParam(defaultValue = "300") int seconds,
            @RequestParam(defaultValue = "true") boolean enableTimer,
            @RequestParam(required = false) String publishTime
    ) {
        StreamSession stream = streamRepository.findById(id).orElse(null);
        if (stream == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Stream not found: " + id));
        }

        ProductionPipelineService.MediaProductionOutcome outcome = preview
                ? pipelineService.producePreviewClip(id, seconds, enableTimer)
                : pipelineService.produceAndValidate(id, enableTimer);

        if (!outcome.success() || outcome.outputFilePath() == null) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", false);
            body.put("error", outcome.error());
            body.put("production", outcome);
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(body);
        }

        LocalDateTime publish = resolvePublishTime(publishTime, stream);
        int durationSeconds = preview
                ? seconds
                : Math.max(60, (stream.getDurationMinutes() != null ? stream.getDurationMinutes() : 10) * 60);

        try {
            VideoBundleService.VideoBundle bundle = bundleService.createBundleForStream(
                    id, Paths.get(outcome.outputFilePath()), durationSeconds, publish
            );
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", true);
            body.put("bundle", bundle);
            body.put("production", outcome);
            return ResponseEntity.ok(body);
        } catch (RuntimeException ex) {
            log.error("[VideoBundle] Packaging failed for stream {}: {}", id, ex.getMessage(), ex);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", false);
            body.put("error", "Packaging failed: " + ex.getMessage());
            body.put("renderedVideo", outcome.outputFilePath());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
        }
    }

    @GetMapping("/bundles")
    public List<VideoBundleService.BundleSummary> listBundles() {
        return bundleService.listBundles();
    }

    /**
     * Returns the YouTube metadata for the stream's current scene without rendering.
     */
    @GetMapping("/streams/{id}/youtube-metadata")
    public ResponseEntity<Object> metadataPreview(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(pipelineService.buildMetadataForStream(id));
        } catch (RuntimeException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", ex.getMessage()));
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private LocalDateTime resolvePublishTime(String publishTime, StreamSession stream) {
        if (publishTime != null && !publishTime.isBlank()) {
            try {
                return LocalDateTime.parse(publishTime);
            } catch (DateTimeParseException ex) {
                log.warn("[VideoBundle] Ignoring unparseable publishTime '{}': {}", publishTime, ex.getMessage());
            }
        }
        if (stream.getScheduledStart() != null) {
            return stream.getScheduledStart();
        }
        return LocalDateTime.now();
    }
}

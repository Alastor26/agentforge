package com.aistreaming.agentforge.service;

import com.aistreaming.agentforge.config.AgentForgeProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * High-performance FFmpeg media processing service.
 * Handles loop generation, audio mixing, timer overlays, and stream assembly.
 */
@Service
public class FfmpegMediaService {

    private static final Logger log = LoggerFactory.getLogger(FfmpegMediaService.class);

    private final MediaToolHealthService toolHealthService;
    private final AgentForgeProperties properties;

    public FfmpegMediaService(MediaToolHealthService toolHealthService, AgentForgeProperties properties) {
        this.toolHealthService = toolHealthService;
        this.properties = properties;
    }

    /**
     * Builds a cinematic, multi-angle animated base loop from a scene artwork:
     * - If {@code durationSeconds >= 10}: smooth crossfaded cuts between
     *   (1) Wide Room Establishing Shot with gentle breathing drift,
     *   (2) Medium Desk & Character Focus Shot, and
     *   (3) Cozy Window & Sleeping Cat Shot, plus subtle warm lamp vignette.
     * - For short test clips (< 10s): smooth breathing vignette loop.
     */
    public ProcessResult createVideoLoop(
            Path inputVisual,
            Path outputMp4,
            int durationSeconds,
            int width,
            int height,
            int fps
    ) {
        ensureParentDirectory(outputMp4);

        List<String> cmd = new ArrayList<>();
        cmd.add(toolHealthService.getFfmpegPath());
        cmd.add("-y"); // overwrite output

        if (durationSeconds >= 10) {
            int seg1 = Math.max(4, durationSeconds / 3 + 1);
            int seg2 = Math.max(4, durationSeconds / 3 + 1);
            int seg3 = Math.max(4, durationSeconds - seg1 - seg2 + 3);
            double fade = 1.2;
            double offset1 = seg1 - fade;
            double offset2 = offset1 + seg2 - fade;

            cmd.add("-loop"); cmd.add("1"); cmd.add("-t"); cmd.add(String.valueOf(seg1)); cmd.add("-i"); cmd.add(inputVisual.toAbsolutePath().toString());
            cmd.add("-loop"); cmd.add("1"); cmd.add("-t"); cmd.add(String.valueOf(seg2)); cmd.add("-i"); cmd.add(inputVisual.toAbsolutePath().toString());
            cmd.add("-loop"); cmd.add("1"); cmd.add("-t"); cmd.add(String.valueOf(seg3)); cmd.add("-i"); cmd.add(inputVisual.toAbsolutePath().toString());

            // 3 distinct camera framings with subtle breathing drift + cozy lamp vignette
            String baseScale = String.format(
                    "scale=%d:%d:force_original_aspect_ratio=increase,crop=%d:%d,setsar=1",
                    width, height, width, height);
            String v0 = String.format("[0:v]%s,zoompan=z='1+0.025*sin(PI*on/%d)':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d=1:s=%dx%d:fps=%d,vignette=PI/6[v0];",
                    baseScale, seg1 * fps, width, height, fps);
            String v1 = String.format("[1:v]%s,crop=iw*0.86:ih*0.86:iw*0.04:ih*0.08,scale=%d:%d,zoompan=z='1.01+0.02*on/%d':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d=1:s=%dx%d:fps=%d,vignette=PI/6[v1];",
                    baseScale, width, height, seg2 * fps, width, height, fps);
            String v2 = String.format("[2:v]%s,crop=iw*0.84:ih*0.84:iw*0.16:ih*0.08,scale=%d:%d,zoompan=z='1.03-0.02*on/%d':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':d=1:s=%dx%d:fps=%d,vignette=PI/6[v2];",
                    baseScale, width, height, seg3 * fps, width, height, fps);
            String xf = String.format(
                    "[v0][v1]xfade=transition=fade:duration=%.1f:offset=%.1f[vx];[vx][v2]xfade=transition=fade:duration=%.1f:offset=%.1f,trim=duration=%d,setpts=PTS-STARTPTS,format=yuv420p[out]",
                    fade, offset1, fade, offset2, durationSeconds);

            cmd.add("-filter_complex");
            cmd.add(v0 + v1 + v2 + xf);
            cmd.add("-map");
            cmd.add("[out]");
        } else {
            cmd.add("-loop");
            cmd.add("1");
            cmd.add("-i");
            cmd.add(inputVisual.toAbsolutePath().toString());
            cmd.add("-t");
            cmd.add(String.valueOf(durationSeconds));
            cmd.add("-vf");
            cmd.add(String.format("scale=%d:%d:force_original_aspect_ratio=decrease,pad=%d:%d:(ow-iw)/2:(oh-ih)/2,vignette=PI/6,format=yuv420p",
                    width, height, width, height));
        }

        cmd.add("-c:v");
        cmd.add("libx264");
        cmd.add("-r");
        cmd.add(String.valueOf(fps));
        cmd.add("-pix_fmt");
        cmd.add("yuv420p");
        cmd.add(outputMp4.toAbsolutePath().toString());

        log.info("[FfmpegMedia] Rendering animated multi-angle loop ({}s @ {}x{}): {}", durationSeconds, width, height, outputMp4);
        return executeCommand(cmd, 180);
    }

    /**
     * Mixes music and ambient audio tracks with custom volume weights and loops to target duration.
     */
    public ProcessResult mixAudio(
            Path musicTrack,
            Path ambienceTrack,
            Path outputAudio,
            double musicVolume,
            double ambienceVolume,
            int targetSeconds
    ) {
        ensureParentDirectory(outputAudio);

        List<String> cmd = new ArrayList<>();
        cmd.add(toolHealthService.getFfmpegPath());
        cmd.add("-y");

        boolean hasAmbience = ambienceTrack != null && Files.exists(ambienceTrack);

        cmd.add("-stream_loop");
        cmd.add("-1");
        cmd.add("-i");
        cmd.add(musicTrack.toAbsolutePath().toString());

        if (hasAmbience) {
            cmd.add("-stream_loop");
            cmd.add("-1");
            cmd.add("-i");
            cmd.add(ambienceTrack.toAbsolutePath().toString());
            cmd.add("-filter_complex");
            cmd.add(String.format("[0:a]volume=%.2f[a0];[1:a]volume=%.2f[a1];[a0][a1]amix=inputs=2:duration=first:dropout_transition=2[out]",
                    musicVolume, ambienceVolume));
            cmd.add("-map");
            cmd.add("[out]");
        } else {
            cmd.add("-filter_complex");
            cmd.add(String.format("[0:a]volume=%.2f[out]", musicVolume));
            cmd.add("-map");
            cmd.add("[out]");
        }

        cmd.add("-t");
        cmd.add(String.valueOf(targetSeconds));
        cmd.add("-c:a");
        cmd.add("aac");
        cmd.add("-b:a");
        cmd.add("192k");
        cmd.add(outputAudio.toAbsolutePath().toString());

        log.info("[FfmpegMedia] Mixing audio tracks (duration: {}s) to: {}", targetSeconds, outputAudio);
        return executeCommand(cmd, 180);
    }

    /**
     * Stitches multiple distinct music tracks together using 3-second triangular crossfades
     * ({@code acrossfade=d=3:c1=tri:c2=tri}) and layers continuous scene ambience underneath.
     */
    public ProcessResult stitchAndMixAudio(
            List<Path> musicTracks,
            Path ambienceTrack,
            Path outputAudio,
            double musicVolume,
            double ambienceVolume,
            int targetSeconds
    ) {
        return stitchAndMixAudio(musicTracks, ambienceTrack, null, outputAudio, musicVolume, ambienceVolume, 0.0, targetSeconds);
    }

    /**
     * 3-bus audio mixer: crossfades distinct music tracks, layers weather ambience,
     * and mixes audible character/room foley (writing, pages, laptop, cat) underneath.
     */
    public ProcessResult stitchAndMixAudio(
            List<Path> musicTracks,
            Path ambienceTrack,
            Path foleyTrack,
            Path outputAudio,
            double musicVolume,
            double ambienceVolume,
            double foleyVolume,
            int targetSeconds
    ) {
        if (musicTracks == null || musicTracks.isEmpty()) {
            return new ProcessResult(false, -1, "", "At least one music track is required.");
        }

        boolean hasAmbience = ambienceTrack != null && Files.exists(ambienceTrack);
        boolean hasFoley = foleyTrack != null && Files.exists(foleyTrack) && foleyVolume > 0.0;

        if (musicTracks.size() == 1 && !hasFoley) {
            return mixAudio(musicTracks.get(0), ambienceTrack, outputAudio, musicVolume, ambienceVolume, targetSeconds);
        }

        ensureParentDirectory(outputAudio);

        List<String> cmd = new ArrayList<>();
        cmd.add(toolHealthService.getFfmpegPath());
        cmd.add("-y");

        for (Path track : musicTracks) {
            cmd.add("-i");
            cmd.add(track.toAbsolutePath().toString());
        }

        int nextIdx = musicTracks.size();
        int ambienceIdx = -1;
        int foleyIdx = -1;
        if (hasAmbience) {
            ambienceIdx = nextIdx++;
            cmd.add("-stream_loop");
            cmd.add("-1");
            cmd.add("-i");
            cmd.add(ambienceTrack.toAbsolutePath().toString());
        }
        if (hasFoley) {
            foleyIdx = nextIdx;
            cmd.add("-stream_loop");
            cmd.add("-1");
            cmd.add("-i");
            cmd.add(foleyTrack.toAbsolutePath().toString());
        }

        StringBuilder fc = new StringBuilder();
        if (musicTracks.size() == 1) {
            fc.append(String.format("[0:a]aloop=loop=-1:size=2e+09,volume=%.2f[m];", musicVolume));
        } else {
            String prevLabel = "[0:a]";
            for (int i = 1; i < musicTracks.size(); i++) {
                String nextLabel = (i == musicTracks.size() - 1) ? "[stitched]" : "[cf" + i + "]";
                fc.append(prevLabel)
                  .append("[").append(i).append(":a]")
                  .append("acrossfade=d=3:c1=tri:c2=tri")
                  .append(nextLabel)
                  .append(";");
                prevLabel = nextLabel;
            }
            fc.append(String.format("[stitched]aloop=loop=-1:size=2e+09,volume=%.2f[m];", musicVolume));
        }

        StringBuilder mixInputs = new StringBuilder("[m]");
        int busCount = 1;
        if (hasAmbience) {
            fc.append(String.format("[%d:a]volume=%.2f[amb];", ambienceIdx, ambienceVolume));
            mixInputs.append("[amb]");
            busCount++;
        }
        if (hasFoley) {
            fc.append(String.format("[%d:a]volume=%.2f[fol];", foleyIdx, foleyVolume));
            mixInputs.append("[fol]");
            busCount++;
        }

        if (busCount > 1) {
            fc.append(mixInputs)
              .append("amix=inputs=").append(busCount)
              .append(":duration=first:dropout_transition=2:normalize=0[out]");
        } else {
            fc.append("[m]acopy[out]");
        }

        cmd.add("-filter_complex");
        cmd.add(fc.toString());
        cmd.add("-map");
        cmd.add("[out]");
        cmd.add("-t");
        cmd.add(String.valueOf(targetSeconds));
        cmd.add("-c:a");
        cmd.add("aac");
        cmd.add("-b:a");
        cmd.add("192k");
        cmd.add(outputAudio.toAbsolutePath().toString());

        log.info("[FfmpegMedia] Crossfade-stitching {} tracks + ambience ({}s) -> {}",
                musicTracks.size(), targetSeconds, outputAudio);
        return executeCommand(cmd, Math.max(180, targetSeconds / 2));
    }

    /**
     * Assembles the complete video file with synchronized audio and subtle elapsed study timer overlay.
     */
    public ProcessResult assembleStreamVideo(
            Path videoLoop,
            Path audioTrack,
            Path outputVideo,
            int durationMinutes,
            boolean enableTimer,
            int fps
    ) {
        return assembleStreamVideoSeconds(videoLoop, audioTrack, outputVideo, durationMinutes * 60, enableTimer, fps);
    }

    /**
     * Assembles a video file of exact {@code totalSeconds} duration with sample-accurate A/V sync
     * and an optional elapsed study timer overlay.
     */
    public ProcessResult assembleStreamVideoSeconds(
            Path videoLoop,
            Path audioTrack,
            Path outputVideo,
            int totalSeconds,
            boolean enableTimer,
            int fps
    ) {
        ensureParentDirectory(outputVideo);

        List<String> cmd = new ArrayList<>();
        cmd.add(toolHealthService.getFfmpegPath());
        cmd.add("-y");

        // Loop video input with clean PTS generation for drift-free looping
        cmd.add("-fflags");
        cmd.add("+genpts");
        cmd.add("-stream_loop");
        cmd.add("-1");
        cmd.add("-i");
        cmd.add(videoLoop.toAbsolutePath().toString());

        // Loop audio input
        cmd.add("-stream_loop");
        cmd.add("-1");
        cmd.add("-i");
        cmd.add(audioTrack.toAbsolutePath().toString());

        // Visual filters (Elapsed study timer in bottom right: hh:mm:ss)
        if (enableTimer) {
            String fontOption = resolveDrawtextFontOption();
            cmd.add("-vf");
            cmd.add("drawtext=" + fontOption + "text='%{pts\\:gmtime\\:0\\:%H\\\\\\:%M\\\\\\:%S}':" +
                    "x=w-tw-40:y=h-th-30:" +
                    "fontcolor=white@0.65:fontsize=28:box=1:boxcolor=black@0.35:boxborderw=8");
        }

        // Keep audio timestamps locked to video start (prevents A/V drift on long loops)
        cmd.add("-af");
        cmd.add("aresample=async=1:first_pts=0");

        cmd.add("-t");
        cmd.add(String.valueOf(totalSeconds));
        cmd.add("-c:v");
        cmd.add("libx264");
        cmd.add("-preset");
        cmd.add("veryfast");
        cmd.add("-b:v");
        cmd.add("4500k");
        cmd.add("-fps_mode");
        cmd.add("cfr");
        cmd.add("-r");
        cmd.add(String.valueOf(fps));
        cmd.add("-g");
        cmd.add(String.valueOf(fps * 2)); // 2s GOP keyframe interval for YouTube Live
        cmd.add("-c:a");
        cmd.add("aac");
        cmd.add("-b:a");
        cmd.add("192k");
        cmd.add("-pix_fmt");
        cmd.add("yuv420p");
        cmd.add("-movflags");
        cmd.add("+faststart");
        cmd.add(outputVideo.toAbsolutePath().toString());

        log.info("[FfmpegMedia] Assembling {}s stream video ({}fps, timer={}) to: {}",
                totalSeconds, fps, enableTimer, outputVideo);
        return executeCommand(cmd, Math.max(300, totalSeconds / 4));
    }

    /**
     * Probes media metadata using ffprobe, matching codecs strictly by stream type.
     */
    public MediaProbeResult probeMedia(Path mediaPath) {
        if (!Files.exists(mediaPath)) {
            return new MediaProbeResult(false, 0, 0, 0, "none", "none", "File not found: " + mediaPath);
        }

        List<String> cmd = List.of(
                toolHealthService.getFfprobePath(),
                "-v", "error",
                "-show_entries", "format=duration:stream=width,height,codec_name,codec_type",
                "-of", "default=noprint_wrappers=0",
                mediaPath.toAbsolutePath().toString()
        );

        ProcessResult result = executeCommand(cmd, 15);
        if (!result.success()) {
            return new MediaProbeResult(false, 0, 0, 0, "none", "none", result.error());
        }

        double duration = 0;
        int width = 0;
        int height = 0;
        String videoCodec = "none";
        String audioCodec = "none";

        boolean inStream = false;
        String streamCodec = null;
        String streamType = null;
        int streamWidth = 0;
        int streamHeight = 0;

        for (String rawLine : result.output().split("\r?\n")) {
            String line = rawLine.trim();
            if ("[STREAM]".equals(line)) {
                inStream = true;
                streamCodec = null;
                streamType = null;
                streamWidth = 0;
                streamHeight = 0;
            } else if ("[/STREAM]".equals(line)) {
                if (inStream && "video".equalsIgnoreCase(streamType)) {
                    if (streamCodec != null && "none".equals(videoCodec)) {
                        videoCodec = streamCodec;
                    }
                    if (streamWidth > 0) width = streamWidth;
                    if (streamHeight > 0) height = streamHeight;
                } else if (inStream && "audio".equalsIgnoreCase(streamType)) {
                    if (streamCodec != null && "none".equals(audioCodec)) {
                        audioCodec = streamCodec;
                    }
                }
                inStream = false;
            } else if (line.startsWith("duration=")) {
                try {
                    duration = Double.parseDouble(line.substring("duration=".length()));
                } catch (NumberFormatException ignored) {}
            } else if (inStream && line.startsWith("width=")) {
                try {
                    streamWidth = Integer.parseInt(line.substring("width=".length()));
                } catch (NumberFormatException ignored) {}
            } else if (inStream && line.startsWith("height=")) {
                try {
                    streamHeight = Integer.parseInt(line.substring("height=".length()));
                } catch (NumberFormatException ignored) {}
            } else if (inStream && line.startsWith("codec_name=")) {
                streamCodec = line.substring("codec_name=".length());
            } else if (inStream && line.startsWith("codec_type=")) {
                streamType = line.substring("codec_type=".length());
            }
        }

        return new MediaProbeResult(true, duration, width, height, videoCodec, audioCodec, null);
    }

    private String resolveDrawtextFontOption() {
        List<String> candidates = List.of(
                "C:/Windows/Fonts/segoeui.ttf",
                "C:/Windows/Fonts/arial.ttf",
                "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
        );
        for (String candidate : candidates) {
            if (Files.exists(Paths.get(candidate))) {
                String escaped = candidate.replace(":", "\\:");
                return "fontfile='" + escaped + "':";
            }
        }
        return "";
    }

    private void ensureParentDirectory(Path filePath) {
        try {
            if (filePath.getParent() != null) {
                Files.createDirectories(filePath.getParent());
            }
        } catch (Exception ex) {
            log.warn("[FfmpegMedia] Failed creating parent directories for {}: {}", filePath, ex.getMessage());
        }
    }

    private ProcessResult executeCommand(List<String> command, int timeoutSeconds) {
        try {
            Process process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start();

            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }

            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return new ProcessResult(false, -1, output.toString(), "Execution timed out after " + timeoutSeconds + "s");
            }

            int exitCode = process.exitValue();
            return new ProcessResult(exitCode == 0, exitCode, output.toString(), exitCode == 0 ? null : "Process exited with code " + exitCode);
        } catch (Exception ex) {
            return new ProcessResult(false, -1, "", ex.getMessage());
        }
    }

    public record ProcessResult(boolean success, int exitCode, String output, String error) {}

    public record MediaProbeResult(
            boolean valid,
            double durationSeconds,
            int width,
            int height,
            String videoCodec,
            String audioCodec,
            String errorMessage
    ) {}
}

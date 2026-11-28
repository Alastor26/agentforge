package com.aistreaming.agentforge.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Discovers and verifies local media tooling availability (FFmpeg / FFprobe).
 * Resolves binaries from system PATH or the local WinGet installation directory.
 */
@Service
public class MediaToolHealthService {

    private static final Logger log = LoggerFactory.getLogger(MediaToolHealthService.class);

    private static final String DEFAULT_WINGET_FFMPEG_DIR = System.getProperty("user.home")
            + "\\AppData\\Local\\Microsoft\\WinGet\\Packages\\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\\ffmpeg-9.1-full_build\\bin";

    private String resolvedFfmpegPath;
    private String resolvedFfprobePath;

    public MediaToolHealthService() {
        resolveBinaries();
    }

    /**
     * Finds and caches absolute paths for ffmpeg and ffprobe.
     */
    public synchronized void resolveBinaries() {
        this.resolvedFfmpegPath = locateExecutable("ffmpeg").orElse("ffmpeg");
        this.resolvedFfprobePath = locateExecutable("ffprobe").orElse("ffprobe");
        log.info("[MediaToolHealth] Resolved ffmpeg='{}', ffprobe='{}'", resolvedFfmpegPath, resolvedFfprobePath);
    }

    public String getFfmpegPath() {
        if (resolvedFfmpegPath == null) {
            resolveBinaries();
        }
        return resolvedFfmpegPath;
    }

    public String getFfprobePath() {
        if (resolvedFfprobePath == null) {
            resolveBinaries();
        }
        return resolvedFfprobePath;
    }

    public ToolStatus checkFfmpeg() {
        return probeCommand(getFfmpegPath(), "-version");
    }

    public ToolStatus checkFfprobe() {
        return probeCommand(getFfprobePath(), "-version");
    }

    private Optional<String> locateExecutable(String baseName) {
        String exeName = System.getProperty("os.name").toLowerCase().contains("win") ? baseName + ".exe" : baseName;

        // 1. Check known local WinGet directory
        Path wingetPath = Paths.get(DEFAULT_WINGET_FFMPEG_DIR, exeName);
        if (Files.isExecutable(wingetPath)) {
            return Optional.of(wingetPath.toAbsolutePath().toString());
        }

        // 2. Check if callable from PATH directly
        ToolStatus pathCheck = probeCommand(baseName, "-version");
        if (pathCheck.available()) {
            return Optional.of(baseName);
        }

        // 3. Scan PATH environment variable entries
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String segment : pathEnv.split(File.pathSeparator)) {
                try {
                    Path candidate = Paths.get(segment.trim(), exeName);
                    if (Files.isExecutable(candidate)) {
                        return Optional.of(candidate.toAbsolutePath().toString());
                    }
                } catch (Exception ignored) {
                }
            }
        }

        return Optional.empty();
    }

    private ToolStatus probeCommand(String... command) {
        try {
            Process process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start();
            boolean finished = process.waitFor(5, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return new ToolStatus(false, "Timed out probing " + command[0]);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String firstLine = reader.readLine();
                boolean ok = process.exitValue() == 0 && firstLine != null && !firstLine.isBlank();
                return new ToolStatus(ok, firstLine != null ? firstLine : "Exit code " + process.exitValue());
            }
        } catch (Exception ex) {
            return new ToolStatus(false, ex.getMessage());
        }
    }

    public record ToolStatus(boolean available, String detail) {}
}

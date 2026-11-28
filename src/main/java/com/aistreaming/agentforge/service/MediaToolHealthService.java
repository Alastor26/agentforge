package com.aistreaming.agentforge.service;

import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

/**
 * Verifies local media tooling availability (FFmpeg / FFprobe) with bounded timeouts.
 */
@Service
public class MediaToolHealthService {

    /**
     * Checks whether {@code ffmpeg} is callable and returns its first version line.
     */
    public ToolStatus checkFfmpeg() {
        return probeCommand("ffmpeg", "-version");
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

package com.darkstudio.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class MediaProbe {

    public static double getDuration(String filePath) throws IOException, InterruptedException {

        Process process = getProcess(filePath);

        String output;

        try {
            try (var stream = process.getInputStream()) {
                output = new String(
                        stream.readAllBytes(),
                        StandardCharsets.UTF_8
                ).trim();

                int exitCode = process.waitFor();

                if (exitCode != 0) {
                    throw new IllegalStateException("FFprobe failed with exit code: " + exitCode);
                }
            }
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }

        double duration;

        try {
            duration = Double.parseDouble(output);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Media duration unavailable: " + filePath, e);
        }

        if (!Double.isFinite(duration) || duration <= 0) {
            throw new IllegalStateException("Media duration unavailable: " + output);
        }

        return duration;
    }

    private static Process getProcess(String filePath) throws IOException {
        if(filePath.isBlank()) {
            throw new IllegalArgumentException("File path cannot be blank");
        }

        Path file = Path.of(filePath).toAbsolutePath();

        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("Media file not found: " + file);
        }

        return new ProcessBuilder(
              "ffprobe",
              "-v",
              "error",
              "-show_entries",
              "format=duration",
              "-of",
              "default=noprint_wrappers=1:nokey=1",
              file.toString()
        )
                .redirectError(ProcessBuilder.Redirect.INHERIT)
                .start();
    }
}

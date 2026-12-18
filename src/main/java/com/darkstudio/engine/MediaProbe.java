package com.darkstudio.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

public class MediaProbe {

    public static double getDuration(String filePath) throws IOException, InterruptedException {

        String output;
        // Read only after exit. A blocked stdout pipe must never bypass the deadline.
        Path result = Files.createTempFile("dark-probe-", ".txt");
        try {
            Process process = getProcess(filePath, result);
            MediaProcess.await(process, "FFprobe", Duration.ofSeconds(30));
            try (var stream = Files.newInputStream(result)) {
                output = new String(stream.readNBytes(128), StandardCharsets.UTF_8).trim();
            }
        } finally {
            Files.deleteIfExists(result);
        }

        double duration;

        try {
            duration = Double.parseDouble(output);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Media duration unavailable");
        }

        if (!Double.isFinite(duration) || duration <= 0) {
            throw new IllegalStateException("Media duration unavailable");
        }

        return duration;
    }

    private static Process getProcess(String filePath, Path result) throws IOException {
        if(filePath.isBlank()) {
            throw new IllegalArgumentException("File path cannot be blank");
        }

        Path file = Path.of(filePath).toAbsolutePath();

        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("Media file not found");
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
                .redirectOutput(result.toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
    }
}

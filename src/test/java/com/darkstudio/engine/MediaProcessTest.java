package com.darkstudio.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class MediaProcessTest {
    private Process continuousAudio() throws IOException {
        return new ProcessBuilder("ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi",
                "-i", "anullsrc", "-f", "s16le", "pipe:1")
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
    }

    @Test
    void terminatesProducerEvenWhenOutputIsNotRead() throws Exception {
        Process process = continuousAudio();
        try {
            var error = assertThrows(IOException.class,
                    () -> MediaProcess.await(process, "FFmpeg", Duration.ofMillis(500)));
            assertEquals("FFmpeg timed out", error.getMessage());
            assertFalse(process.isAlive());
        } finally {
            process.destroyForcibly();
            process.getInputStream().close();
        }
    }

    @Test
    void interruptionStopsChildAndPropagates() throws Exception {
        Process process = continuousAudio();
        try {
            Thread.currentThread().interrupt();
            assertThrows(InterruptedException.class,
                    () -> MediaProcess.await(process, "FFmpeg", Duration.ofSeconds(2)));
            assertFalse(process.isAlive());
        } finally {
            Thread.interrupted();
            process.destroyForcibly();
            process.getInputStream().close();
        }
    }
}

package com.darkstudio.engine;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

final class MediaProcess {
    private static final Logger LOGGER = LoggerFactory.getLogger(MediaProcess.class);

    private MediaProcess() {}

    static void await(Process process, String tool, Duration limit) throws IOException, InterruptedException {
        try {
            if (!process.waitFor(limit.toMillis(), TimeUnit.MILLISECONDS)) {
                LOGGER.error("{} timed out after {}", tool, limit);
                throw new IOException(tool + " timed out");
            }
            if (process.exitValue() != 0) {
                LOGGER.error("{} failed with exit code {}", tool, process.exitValue());
                throw new IOException(tool + " failed with exit code " + process.exitValue());
            }
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
        }
    }
}

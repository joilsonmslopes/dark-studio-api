
package com.darkstudio.service;

import com.darkstudio.engine.VideoRenderer;
import com.darkstudio.enumeration.VideoStatus;
import com.darkstudio.model.VideoJob;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Service
public class VideoService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(VideoService.class);

    private final Path assetsDirectory;

    private final Path outputDirectory;

    private final Map<UUID, VideoJob> jobs =
            new ConcurrentHashMap<>();

    private final ExecutorService executor =
            new ThreadPoolExecutor(
                    1,
                    1,
                    0L,
                    TimeUnit.MILLISECONDS,
                    new ArrayBlockingQueue<>(2)
            );

    public VideoService(
            @Value("${dark-studio.assets-dir}")
            String assetsDirectory,
            @Value("${dark-studio.output-dir}")
            String outputDirectory) {

        this.assetsDirectory = Path.of(
                assetsDirectory
        ).toAbsolutePath().normalize();

        this.outputDirectory = Path.of(
                outputDirectory
        ).toAbsolutePath().normalize();
    }

    public VideoJob generate() {

        UUID id = UUID.randomUUID();

        VideoJob job = new VideoJob(
                id,
                VideoStatus.PENDING,
                null
        );

        jobs.put(id, job);

        try {
            executor.submit(() -> process(id));

        } catch (RejectedExecutionException exception) {

            jobs.remove(id);

            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Video processing queue is full"
            );
        }

        return job;
    }

    private void process(UUID id) {

        updateStatus(
                id,
                VideoStatus.PROCESSING,
                null
        );

        try {
            Path imagesDirectory =
                    assetsDirectory.resolve("images");

            Path narration =
                    assetsDirectory.resolve(
                            "audio/narration.mp3"
                    );

            Path music =
                    assetsDirectory.resolve(
                            "audio/background.mp3"
                    );

            List<Path> scenes;

            try (var files = Files.list(imagesDirectory)) {

                scenes = files
                        .filter(Files::isRegularFile)
                        .filter(this::isImage)
                        .sorted()
                        .toList();
            }

            Files.createDirectories(outputDirectory);

            Path output = outputDirectory.resolve(
                    id + ".mp4"
            );

            VideoRenderer.render(
                    scenes,
                    narration,
                    Files.isRegularFile(music)
                            ? music
                            : null,
                    output
            );

            updateStatus(
                    id,
                    VideoStatus.COMPLETED,
                    null
            );

            LOGGER.info("Video completed: {}", id);

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            updateStatus(
                    id,
                    VideoStatus.FAILED,
                    "Video processing interrupted"
            );

            LOGGER.error(
                    "Video processing interrupted: {}",
                    id,
                    exception
            );

        } catch (Exception exception) {

            updateStatus(
                    id,
                    VideoStatus.FAILED,
                    "Video generation failed. Check server logs."
            );

            LOGGER.error(
                    "Video generation failed: {}",
                    id,
                    exception
            );
        }
    }

    public VideoJob findById(UUID id) {

        VideoJob job = jobs.get(id);

        if (job == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Video not found"
            );
        }

        return job;
    }

    public Path getVideoFile(UUID id) {

        VideoJob job = findById(id);

        if (job.status() != VideoStatus.COMPLETED) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Video is not available yet"
            );
        }

        Path file = outputDirectory.resolve(
                id + ".mp4"
        );

        if (!Files.isRegularFile(file)) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Video file not found"
            );
        }

        return file;
    }

    private void updateStatus(
            UUID id,
            VideoStatus status,
            String error
    ) {
        jobs.put(
                id,
                new VideoJob(id, status, error)
        );
    }

    private boolean isImage(Path file) {

        String name = file.getFileName()
                .toString()
                .toLowerCase(Locale.ROOT);

        return name.endsWith(".jpg")
                || name.endsWith(".jpeg")
                || name.endsWith(".png");
    }

    @PreDestroy
    public void shutdown() {

        executor.shutdownNow();
    }
}

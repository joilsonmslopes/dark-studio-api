
package com.darkstudio.service;

import com.darkstudio.dto.VideoScriptRequest;
import com.darkstudio.engine.VideoRenderer;
import com.darkstudio.enumeration.VideoStatus;
import com.darkstudio.integration.media.MediaProvider;
import com.darkstudio.integration.narration.NarrationProvider;
import com.darkstudio.model.VideoJob;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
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

    private final MediaProvider mediaProvider;

    private final NarrationProvider narrationService;

    private final ObjectMapper objectMapper;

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
            String outputDirectory,

            MediaProvider mediaProvider,

            ObjectMapper objectMapper,

            NarrationProvider narrationService

    ) {

        this.assetsDirectory = Path.of(assetsDirectory)
                .toAbsolutePath()
                .normalize();

        this.outputDirectory = Path.of(outputDirectory)
                .toAbsolutePath()
                .normalize();

        this.mediaProvider = mediaProvider;

        this.objectMapper = objectMapper;

        this.narrationService = narrationService;
    }


    public VideoJob generate(VideoScriptRequest script) {
        if (!"pt-BR".equalsIgnoreCase(script.language())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only pt-BR narration is currently supported"
            );
        }

        UUID id = UUID.randomUUID();

        VideoJob job = new VideoJob(
                id,
                VideoStatus.PENDING,
                null
        );

        jobs.put(id, job);

        try {
            executor.submit(
                    () -> process(id, script)
            );
        } catch (RejectedExecutionException exception) {
            jobs.remove(id);
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Video processing queue is full"
            );
        }

        return job;
    }


    private void process(UUID id, VideoScriptRequest script) {

        updateStatus(
                id,
                VideoStatus.PROCESSING,
                null
        );

        try {

            Path workspace = outputDirectory.resolve(id.toString());

            Path imagesDirectory = workspace.resolve("images");

            Path audioDirectory = workspace.resolve("audio");

            Path music = assetsDirectory.resolve("audio/background.mp3");

            Files.createDirectories(workspace);

            objectMapper.writerWithDefaultPrettyPrinter()
                    .writeValue(
                            workspace.resolve("script.json").toFile(),
                            script
                    );

            // Step 1 - Download images

            LOGGER.info(
                    "Downloading images for video: {}",
                    id
            );

            var scenes = mediaProvider.downloadScenes(
                    script,
                    imagesDirectory
            );

            // Step 2 - Generate narration

            LOGGER.info(
                    "Generating narration for video: {}",
                    id
            );

            Path narration = narrationService.generate(
                    script,
                    audioDirectory
            );

            // Step 3 - Render video

            Path output = outputDirectory.resolve(
                    id + ".mp4"
            );

            LOGGER.info(
                    "Rendering video: {}",
                    id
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

            LOGGER.info(
                    "Video completed: {}",
                    id
            );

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

    @PreDestroy
    public void shutdown() {

        executor.shutdownNow();
    }
}

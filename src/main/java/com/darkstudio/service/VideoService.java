
package com.darkstudio.service;

import com.darkstudio.dto.VideoScriptRequest;
import com.darkstudio.engine.AssSubtitleGenerator;
import com.darkstudio.engine.MediaProbe;
import com.darkstudio.engine.SceneTimeline;
import com.darkstudio.engine.VideoRenderer;
import com.darkstudio.enumeration.VideoStatus;
import com.darkstudio.integration.media.MediaProvider;
import com.darkstudio.integration.narration.ElevenLabsResponse;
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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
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

    private final MusicLibrary musicLibrary;

    private final Path outputDirectory;

    private final MediaProvider mediaProvider;

    private final NarrationProvider narrationService;

    private final ObjectMapper objectMapper;
    private final int maxNarrationCharacters;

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

            MusicLibrary musicLibrary,

            @Value("${dark-studio.output-dir}")
            String outputDirectory,

            MediaProvider mediaProvider,

            ObjectMapper objectMapper,

            NarrationProvider narrationService,

            @Value("${dark-studio.elevenlabs.max-characters}")
            int maxNarrationCharacters

    ) {

        this.musicLibrary = musicLibrary;

        this.outputDirectory = Path.of(outputDirectory)
                .toAbsolutePath()
                .normalize();

        this.mediaProvider = mediaProvider;

        this.objectMapper = objectMapper;

        this.narrationService = narrationService;
        this.maxNarrationCharacters = maxNarrationCharacters;
    }


    public VideoJob generate(VideoScriptRequest script) {
        if (!"pt-BR".equalsIgnoreCase(script.language())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only pt-BR narration is currently supported"
            );
        }

        if (script.narrationText().length() > maxNarrationCharacters) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Narration exceeds character limit");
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

        executeJob(id, () -> {

            Path workspace = outputDirectory.resolve(
                    id.toString()
            );

            Path imagesDirectory = workspace.resolve(
                    "images"
            );

            Path audioDirectory = workspace.resolve(
                    "audio"
            );

            Files.createDirectories(workspace);

            objectMapper.writerWithDefaultPrettyPrinter()
                    .writeValue(
                            workspace.resolve("script.json").toFile(),
                            script
                    );

            LOGGER.info(
                    "Downloading images for video: {}",
                    id
            );

            mediaProvider.downloadScenes(
                    script,
                    imagesDirectory
            );

            LOGGER.info(
                    "Generating narration for video: {}",
                    id
            );

            narrationService.generate(
                    script,
                    audioDirectory
            );

            renderSaved(id);
        });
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


    @FunctionalInterface
    private interface JobAction {

        void execute()
                throws IOException, InterruptedException;
    }

    private void executeJob(UUID id, JobAction action) {

        updateStatus(
                id,
                VideoStatus.PROCESSING,
                null
        );

        try {
            action.execute();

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



    private List<Path> requiredImages(Path workspace, VideoScriptRequest script) {
        if (script == null || script.scenes() == null || script.scenes().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Saved scenes are missing");
        }
        List<Path> images = new ArrayList<>();
        for (int i = 1; i <= script.scenes().size(); i++) {
            Path image = workspace.resolve("images").resolve(String.format(Locale.ROOT, "scene-%02d.jpg", i));
            if (!Files.isRegularFile(image)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Required scene image is missing");
            }
            images.add(image);
        }
        return images;
    }

    private void renderSaved(UUID id) throws IOException, InterruptedException {

        Path workspace = outputDirectory.resolve(id.toString());
        Path scriptFile = workspace.resolve("script.json");
        Path narration = workspace.resolve("audio/narration.mp3");
        Path alignmentFile = workspace.resolve("audio/alignment.json");
        Path subtitlesDirectory = workspace.resolve("subtitles");

        if (!Files.isRegularFile(scriptFile)
                || !Files.isRegularFile(narration)
                || !Files.isRegularFile(alignmentFile)) {

            throw new IllegalStateException(
                    "Required video assets are missing"
            );
        }

        VideoScriptRequest script = objectMapper.readValue(
                scriptFile.toFile(),
                VideoScriptRequest.class
        );

        ElevenLabsResponse.Alignment alignment =
                objectMapper.readValue(
                        alignmentFile.toFile(),
                        ElevenLabsResponse.Alignment.class
                );

        List<Path> scenes = requiredImages(workspace, script);

        double duration = MediaProbe.getDuration(
                narration.toString()
        );

        var timeline = SceneTimeline.build(
                script,
                alignment,
                duration,
                VideoRenderer.FPS
        );

        LOGGER.info(
                "Generating dynamic subtitles for video: {}",
                id
        );

        Path subtitles = AssSubtitleGenerator.generate(

                alignment,

                subtitlesDirectory
        );

        LOGGER.info(
                "Subtitles generated: {}",
                subtitles
        );

        Path output = outputDirectory.resolve(
                id + ".mp4"
        );

        LOGGER.info(
                "Rendering synchronized video with subtitles: {}",
                id
        );

        VideoRenderer.render(
                scenes,
                narration,
                musicLibrary.select(id, script.musicMood(), workspace).orElse(null),
                output,
                timeline,
                subtitles
        );
    }



    public synchronized VideoJob reprocess(UUID id) {

        VideoJob previousJob = jobs.get(id);

        if (previousJob != null
                && (previousJob.status() == VideoStatus.PENDING
                || previousJob.status() == VideoStatus.PROCESSING)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Video is already being processed"
            );
        }

        Path workspace = outputDirectory.resolve(
                id.toString()
        );

        if (!Files.isDirectory(workspace)) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Video workspace not found"
            );
        }

        if (!Files.isRegularFile(
                workspace.resolve("script.json")
        )
                || !Files.isRegularFile(
                workspace.resolve("audio/narration.mp3")
        )
                || !Files.isRegularFile(
                workspace.resolve("audio/alignment.json")
        )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Required video assets are missing"
            );
        }

        try {
            requiredImages(workspace, objectMapper.readValue(
                    workspace.resolve("script.json").toFile(), VideoScriptRequest.class));
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Saved script cannot be read");
        }

        VideoJob job = new VideoJob(
                id,
                VideoStatus.PENDING,
                null
        );

        jobs.put(id, job);

        try {

            executor.submit(
                    () -> executeJob(
                            id,
                            () -> renderSaved(id)
                    )
            );

        } catch (RejectedExecutionException exception) {

            if (previousJob == null) {

                jobs.remove(id);

            } else {

                jobs.put(id, previousJob);
            }

            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Video processing queue is full"
            );
        }

        return job;
    }



    @PreDestroy
    public void shutdown() {

        executor.shutdownNow();
    }
}

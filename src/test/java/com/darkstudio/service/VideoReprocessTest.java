package com.darkstudio.service;

import com.darkstudio.controller.VideoController;
import com.darkstudio.enumeration.VideoStatus;
import com.darkstudio.integration.media.MediaProvider;
import com.darkstudio.integration.narration.NarrationProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VideoReprocessTest {
    @TempDir Path temp;

    @Test
    void reprocessesOfflineWithoutCallingProviders() throws Exception {
        String sample = System.getenv("DARK_STUDIO_TEST_WORKSPACE");
        boolean local = sample != null && !sample.isBlank();
        var mapper = new ObjectMapper();
        Path output = local ? Files.createTempDirectory(Path.of("target"), "review-") : temp;
        UUID id = UUID.randomUUID();
        Path job = Files.createDirectory(output.resolve(id.toString()));
        if (local) {
            Path input = Path.of(sample);
            for (String name : new String[]{"script.json", "audio/alignment.json", "audio/narration.mp3"}) {
                Files.createDirectories(job.resolve(name).getParent());
                Files.copy(input.resolve(name), job.resolve(name));
            }
            Files.createDirectory(job.resolve("images"));
            int count = mapper.readTree(job.resolve("script.json").toFile()).path("scenes").size();
            for (int i = 1; i <= count; i++) {
                String name = String.format(java.util.Locale.ROOT, "images/scene-%02d.jpg", i);
                Files.copy(input.resolve(name), job.resolve(name));
            }
        } else {
            Files.createDirectories(job.resolve("images"));
            Files.createDirectories(job.resolve("audio"));
            ImageIO.write(new BufferedImage(90, 160, BufferedImage.TYPE_INT_RGB),
                    "jpg", job.resolve("images/scene-01.jpg").toFile());
            Files.writeString(job.resolve("script.json"), """
                    {"title":"Test","language":"pt-BR","musicMood":"CALM",
                     "scenes":[{"narration":"A","mediaKeywords":["test"],"effect":"STATIC"}]}
                    """);
            Files.writeString(job.resolve("audio/alignment.json"), """
                    {"characters":["A"],"character_start_times_seconds":[0],
                     "character_end_times_seconds":[0.3]}
                    """);
            assertEquals(0, new ProcessBuilder("ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi",
                    "-i", "sine=frequency=440:duration=0.4", job.resolve("audio/narration.mp3").toString())
                    .start().waitFor());
        }

        var media = mock(MediaProvider.class);
        var narration = mock(NarrationProvider.class);
        var library = new MusicLibrary(local ? "assets" : temp.toString(), mapper);
        var service = new VideoService(library, output.toString(), media, mapper, narration, 2000);
        try {
            var mvc = MockMvcBuilders.standaloneSetup(new VideoController(service)).build();
            String url = "/api/videos/" + id;
            mvc.perform(get(url)).andExpect(status().isNotFound());
            mvc.perform(post(url + "/render")).andExpect(status().isAccepted())
                    .andExpect(header().string("Location", url));
            await().atMost(Duration.ofMinutes(3)).until(() ->
                    switch (service.findById(id).status()) {
                        case COMPLETED, FAILED -> true;
                        default -> false;
                    });
            assertEquals(VideoStatus.COMPLETED, service.findById(id).status());
            Path file = service.getVideoFile(id);
            long length = Files.size(file);
            assertTrue(length > 32);
            mvc.perform(get(url + "/file").header("Range", "bytes=16-31"))
                    .andExpect(status().isPartialContent())
                    .andExpect(header().string("Accept-Ranges", "bytes"))
                    .andExpect(header().string("Content-Range", "bytes 16-31/" + length))
                    .andExpect(content().contentType("video/mp4"))
                    .andExpect(content().bytes(java.util.Arrays.copyOfRange(Files.readAllBytes(file), 16, 32)));
            if (!local) {
                mvc.perform(get(url + "/file")).andExpect(status().isOk())
                        .andExpect(header().string("Content-Disposition", "attachment; filename=\"" + id + ".mp4\""))
                        .andExpect(content().bytes(Files.readAllBytes(file)));
            }
            assertTrue(Files.readString(job.resolve("subtitles/captions.ass")).contains("Dialogue:"));
            if (local) {
                String mood = mapper.readTree(job.resolve("script.json").toFile())
                        .get("musicMood").asText().toLowerCase(java.util.Locale.ROOT);
                Path music = job.resolve("music").resolve(mood);
                assertTrue(Files.isRegularFile(music.resolve("credits.json")));
                assertTrue(Files.size(music.resolve("background.mp3")) > 0);
            } else {
                assertFalse(Files.exists(job.resolve("music")));
            }
            verifyNoInteractions(media, narration);
        } finally {
            service.shutdown();
        }
    }
}

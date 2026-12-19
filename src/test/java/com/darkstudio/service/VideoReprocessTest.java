package com.darkstudio.service;

import com.darkstudio.controller.VideoController;
import com.darkstudio.controller.SceneController;
import com.darkstudio.integration.pixabay.PixabayMediaProvider;
import org.springframework.mock.web.MockMultipartFile;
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
import java.util.List;
import java.util.UUID;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VideoReprocessTest {
    @TempDir Path temp;

    private static final String SCRIPT = """
            {"title":"Test","language":"pt-BR","musicMood":"CALM",
             "scenes":[{"narration":"A","mediaKeywords":["test"],"effect":"STATIC"}]}
            """;

    private static Path image(Path directory) throws Exception {
        Path file = Files.createDirectories(directory).resolve("scene-01.jpg");
        ImageIO.write(new BufferedImage(90, 160, BufferedImage.TYPE_INT_RGB), "jpg", file.toFile());
        return file;
    }

    private static Path audio(Path directory) throws Exception {
        Path file = Files.createDirectories(directory).resolve("narration.mp3");
        Files.writeString(directory.resolve("alignment.json"), """
                {"characters":["A"],"character_start_times_seconds":[0],
                 "character_end_times_seconds":[0.3]}
                """);
        Process tone = new ProcessBuilder("ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi",
                "-i", "sine=frequency=440:duration=0.4", file.toString())
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try {
            assertTrue(tone.waitFor(10, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(0, tone.exitValue());
            return file;
        } finally {
            if (tone.isAlive()) tone.destroyForcibly();
        }
    }

    @Test
    void uploadCreatesIndependentVideoAfterRestart() throws Exception {
        var mapper = new ObjectMapper();
        var pixabay = mock(PixabayMediaProvider.class);
        var voice = mock(NarrationProvider.class);
        var service = new VideoService(new MusicLibrary(temp.toString(), mapper), temp.toString(),
                pixabay, mapper, voice, 2000);
        UUID id = UUID.randomUUID();
        Path source = Files.createDirectory(temp.resolve(id.toString()));
        Path original = image(source.resolve("images"));
        byte[] before = Files.readAllBytes(original);
        audio(source.resolve("audio"));
        Files.writeString(source.resolve("script.json"), SCRIPT);
        String credits = "[{\"scene\":1,\"imageId\":99,\"provider\":\"Pixabay\"}]";
        Files.writeString(source.resolve("images/credits.json"), credits);
        var data = new java.io.ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(180, 320, BufferedImage.TYPE_INT_RGB), "png", data);
        var file = new MockMultipartFile("file", "../private.png", "image/png", data.toByteArray());
        String url = "/api/videos/" + id + "/scenes";
        var mvc = MockMvcBuilders.standaloneSetup(new SceneController(
                new SceneRevisionService(service, pixabay, mapper))).build();
        try {
            mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$[0].number").value(1));
            mvc.perform(get(url + "/1/image")).andExpect(content().bytes(before));
            mvc.perform(get(url + "/0/image")).andExpect(status().isNotFound());
            mvc.perform(multipart(url + "/1/revisions").file(file)).andExpect(status().is4xxClientError());
            mvc.perform(multipart(url + "/1/revisions").file("file", new byte[]{1, 2})
                    .header("X-Dark-Studio", "revision")).andExpect(status().isBadRequest());
            mvc.perform(multipart(url + "/1/revisions").file(file).param("imageId", "9")
                    .header("X-Dark-Studio", "revision")).andExpect(status().isBadRequest());
            try (var files = Files.list(temp)) {
                assertEquals(1, files.count());
            }
            var result = mvc.perform(multipart(url + "/1/revisions").file(file).param("author", "Test")
                            .header("X-Dark-Studio", "revision"))
                    .andExpect(status().isAccepted()).andReturn().getResponse();
            UUID next = UUID.fromString(mapper.readTree(result.getContentAsString()).get("id").asText());
            assertNotEquals(id, next);
            assertEquals("/api/videos/" + next, result.getHeader("Location"));
            await().atMost(Duration.ofSeconds(30)).until(() -> service.findById(next).status() == VideoStatus.COMPLETED);
            Path revision = temp.resolve(next.toString());
            assertTrue(Files.size(service.getVideoFile(next)) > 0);
            assertArrayEquals(before, Files.readAllBytes(original));
            assertEquals(credits, Files.readString(source.resolve("images/credits.json")));
            assertEquals(180, ImageIO.read(revision.resolve("images/scene-01.jpg").toFile()).getWidth());
            var credit = mapper.readTree(revision.resolve("images/credits.json").toFile()).get(0);
            assertEquals("Local", credit.get("provider").asText());
            assertEquals("Test", credit.get("author").asText());
            assertFalse(credit.toString().contains("private"));
            assertEquals(-1, Files.mismatch(source.resolve("audio/narration.mp3"), revision.resolve("audio/narration.mp3")));
            verifyNoInteractions(pixabay, voice);
        } finally {
            service.shutdown();
        }
    }

    @Test
    void generatesThenReprocessesWithoutRepeatingProviders() throws Exception {
        var media = mock(MediaProvider.class);
        var voice = mock(NarrationProvider.class);
        when(media.downloadScenes(any(), any())).thenAnswer(call -> List.of(image(call.getArgument(1))));
        when(voice.generate(any(), any())).thenAnswer(call -> audio(call.getArgument(1)));
        var mapper = new ObjectMapper();
        var library = new MusicLibrary(temp.toString(), mapper);
        var service = new VideoService(library, temp.toString(), media, mapper, voice, 2000);
        try {
            var mvc = MockMvcBuilders.standaloneSetup(new VideoController(service)).build();
            String url = mvc.perform(post("/api/videos").contentType("application/json").content(SCRIPT))
                    .andExpect(status().isAccepted()).andReturn().getResponse().getHeader("Location");
            for (int pass = 0; pass < 2; pass++) {
                if (pass == 1) mvc.perform(post(url + "/render")).andExpect(status().isAccepted());
                await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                        mvc.perform(get(url)).andExpect(jsonPath("$.status").value("COMPLETED")));
                mvc.perform(get(url + "/file")).andExpect(status().isOk())
                        .andExpect(content().contentType("video/mp4"));
            }
            verify(media).downloadScenes(any(), any());
            verify(voice).generate(any(), any());
        } finally {
            service.shutdown();
        }
    }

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
            String category = mapper.readTree(job.resolve("script.json").toFile()).path("musicMood")
                    .asText().toLowerCase(java.util.Locale.ROOT);
            if (category.matches("[a-z]+")) {
                Path music = Path.of("music", category);
                if (Files.isRegularFile(input.resolve(music).resolve("background.mp3"))
                        && Files.isRegularFile(input.resolve(music).resolve("credits.json"))) {
                    Files.createDirectories(job.resolve(music));
                    for (String name : List.of("background.mp3", "credits.json")) {
                        Files.copy(input.resolve(music).resolve(name), job.resolve(music).resolve(name));
                    }
                }
            }
            for (int i = 1; i <= count; i++) {
                String name = String.format(java.util.Locale.ROOT, "images/scene-%02d.jpg", i);
                Files.copy(input.resolve(name), job.resolve(name));
            }
        } else {
            image(job.resolve("images"));
            audio(job.resolve("audio"));
            Files.writeString(job.resolve("script.json"), SCRIPT);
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
            if (!local) {
                byte[] original = Files.readAllBytes(file);
                Files.writeString(job.resolve("audio/narration.mp3"), "invalid audio");
                mvc.perform(post(url + "/render")).andExpect(status().isAccepted());
                await().until(() -> service.findById(id).status() == VideoStatus.FAILED);
                assertArrayEquals(original, Files.readAllBytes(file));
                mvc.perform(get(url + "/file")).andExpect(status().isConflict());
                verifyNoInteractions(media, narration);
            }
        } finally {
            service.shutdown();
        }
    }
}

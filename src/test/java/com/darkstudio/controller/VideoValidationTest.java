package com.darkstudio.controller;

import com.darkstudio.dto.VideoScriptRequest;
import com.darkstudio.enumeration.VideoStatus;
import com.darkstudio.integration.media.MediaProvider;
import com.darkstudio.integration.narration.NarrationProvider;
import com.darkstudio.service.MusicLibrary;
import com.darkstudio.service.VideoService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VideoValidationTest {
    @TempDir Path output;
    private final MediaProvider media = mock(MediaProvider.class);
    private final NarrationProvider voice = mock(NarrationProvider.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private VideoService service;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        service = new VideoService(mock(MusicLibrary.class), output.toString(), media, mapper, voice, 2000);
        mvc = MockMvcBuilders.standaloneSetup(new VideoController(service)).build();
    }

    @AfterEach
    void stop() {
        service.shutdown();
    }

    private String script(String last) throws Exception {
        return mapper.writeValueAsString(new VideoScriptRequest("Test", "pt-BR", null, null,
                VideoScriptRequest.MusicMood.CALM, List.of(
                new VideoScriptRequest.Scene("a".repeat(1000), List.of("sea"), VideoScriptRequest.Effect.STATIC),
                new VideoScriptRequest.Scene(last, List.of("sky"), VideoScriptRequest.Effect.STATIC))));
    }

    @Test
    void rejectsInvalidTransitionsBeforeCallingProviders() throws Exception {
        for (String fields : List.of("{\"transition\":\"UNKNOWN\"}", "{\"transition\":1}", "{\"transitionDuration\":0.5}",
                "{\"transition\":\"CUT\",\"transitionDuration\":0.2}",
                "{\"transition\":\"FADE\",\"transitionDuration\":0}",
                "{\"transition\":\"AUTO\",\"transitionDuration\":1.6}")) {
            var body = mapper.readTree(script("test"));
            ((ObjectNode) body.path("scenes").get(1)).setAll((ObjectNode) mapper.readTree(fields));
            mvc.perform(post("/api/videos").contentType("application/json").content(body.toString()))
                    .andExpect(status().isBadRequest());
        }
        var first = mapper.readTree(script("test"));
        ((ObjectNode) first.path("scenes").get(0)).put("transition", "FADE");
        mvc.perform(post("/api/videos").contentType("application/json").content(first.toString()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(media, voice);
    }

    @Test
    void rejectsOverLimitIncludingSeparatorBeforeQueueOrProviders() throws Exception {
        mvc.perform(post("/api/videos").contentType("application/json").content(script("b".repeat(1000))))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(media, voice);
        try (var files = Files.list(output)) {
            assertTrue(files.findAny().isEmpty());
        }
    }

    @Test
    void acceptsExactlyTwoThousandAfterStrippingAndExposesJobStatus() throws Exception {
        when(media.downloadScenes(any(), any())).thenThrow(new IllegalStateException("Simulated failure"));
        var response = mvc.perform(post("/api/videos").contentType("application/json")
                        .content(script(" " + "b".repeat(999))))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse();
        UUID id = UUID.fromString(mapper.readTree(response.getContentAsString()).get("id").asText());
        await().until(() -> service.findById(id).status() == VideoStatus.FAILED);
        mvc.perform(get(response.getHeader("Location"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));
        verify(media).downloadScenes(any(), any());
        verifyNoInteractions(voice);
    }

    @Test
    void rejectsOverflowAndReleasesQueueAfterProviderFailures() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(media.downloadScenes(any(), any())).thenAnswer(call -> {
            started.countDown();
            release.await(10, TimeUnit.SECONDS);
            throw new java.io.IOException("Simulated failure");
        });
        String body = script("test");
        String first = submit(body);
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS));
            mvc.perform(get(first + "/file")).andExpect(status().isConflict());
            mvc.perform(post(first + "/render")).andExpect(status().isConflict());
            submit(body);
            submit(body);
            mvc.perform(post("/api/videos").contentType("application/json").content(body))
                    .andExpect(status().isTooManyRequests());
        } finally {
            release.countDown();
        }
        await().untilAsserted(() -> mvc.perform(get(first)).andExpect(jsonPath("$.status").value("FAILED")));
        await().untilAsserted(() -> verify(media, times(3)).downloadScenes(any(), any()));
        String next = submit(body);
        await().untilAsserted(() -> mvc.perform(get(next)).andExpect(jsonPath("$.status").value("FAILED")));
        verify(media, times(4)).downloadScenes(any(), any());
        verifyNoInteractions(voice);
    }

    private String submit(String body) throws Exception {
        return mvc.perform(post("/api/videos").contentType("application/json").content(body))
                .andExpect(status().isAccepted()).andReturn().getResponse().getHeader("Location");
    }

    @Test
    void rejectsMissingSecondImageWithoutRegisteringJob() throws Exception {
        UUID id = UUID.randomUUID();
        Path job = output.resolve(id.toString());
        Files.createDirectories(job.resolve("audio"));
        Files.createDirectories(job.resolve("images"));
        Files.writeString(job.resolve("script.json"), script("test"));
        Files.createFile(job.resolve("audio/alignment.json"));
        Files.createFile(job.resolve("audio/narration.mp3"));
        Files.createFile(job.resolve("images/scene-01.jpg"));
        Files.createFile(job.resolve("images/scene-03.jpg"));
        mvc.perform(post("/api/videos/{id}/render", id)).andExpect(status().isConflict());
        mvc.perform(get("/api/videos/{id}", id)).andExpect(status().isNotFound());
        verifyNoInteractions(media, voice);
    }
}

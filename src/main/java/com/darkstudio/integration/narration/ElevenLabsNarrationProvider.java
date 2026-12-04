package com.darkstudio.integration.narration;

import com.darkstudio.dto.VideoScriptRequest;
import com.darkstudio.engine.MediaProbe;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(
        name = "dark-studio.narration.provider",
        havingValue = "elevenlabs"
)
public class ElevenLabsNarrationProvider
        implements NarrationProvider {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(
                    ElevenLabsNarrationProvider.class
            );

    private final RestClient client;

    private final String voiceId;

    private final String modelId;

    private final int maxCharacters;

    public ElevenLabsNarrationProvider(
            @Value("${dark-studio.elevenlabs.api-key}")
            String apiKey,
            @Value("${dark-studio.elevenlabs.voice-id}")
            String voiceId,
            @Value("${dark-studio.elevenlabs.model-id}")
            String modelId,
            @Value("${dark-studio.elevenlabs.max-characters}")
            int maxCharacters
    ) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "ELEVENLABS_API_KEY is not configured"
            );
        }

        if (voiceId == null || voiceId.isBlank()) {
            throw new IllegalStateException(
                    "ELEVENLABS_VOICE_ID is not configured"
            );
        }

        if (maxCharacters <= 0) {
            throw new IllegalArgumentException(
                    "Invalid narration character limit"
            );
        }

        this.voiceId = voiceId;
        this.modelId = modelId;
        this.maxCharacters = maxCharacters;

        var requestFactory = new SimpleClientHttpRequestFactory();

        requestFactory.setConnectTimeout(10000);
        requestFactory.setReadTimeout(120000);

        this.client = RestClient.builder()
                .baseUrl("https://api.elevenlabs.io")
                .requestFactory(requestFactory)
                .defaultHeader("xi-api-key", apiKey)
                .build();
    }

    @Override
    public Path generate( VideoScriptRequest script, Path directory )
            throws IOException, InterruptedException {

        Files.createDirectories(directory);

        String narration = script.scenes()
                .stream()
                .map(VideoScriptRequest.Scene::narration)
                .map(String::strip)
                .collect(Collectors.joining(" "));

        validateNarration(narration);

        Path textFile = directory.resolve("narration.txt");

        Path audioFile = directory.resolve("narration.mp3");

        Files.writeString(
                textFile,
                narration,
                StandardCharsets.UTF_8
        );

        LOGGER.info(
                "Generating ElevenLabs narration: {} characters",
                narration.length()
        );

        byte[] audio = requestAudio(narration);

        if (audio == null || audio.length == 0) {
            throw new IllegalStateException(
                    "ElevenLabs returned an empty audio file"
            );
        }

        Files.write(audioFile, audio);

        try {
            double duration = MediaProbe.getDuration(
                    audioFile.toString()
            );

            LOGGER.info(
                    "Narration generated: {} | Duration: {}s",
                    audioFile,
                    duration
            );
        } catch (IOException | InterruptedException | RuntimeException exception) {
            Files.deleteIfExists(audioFile);
            throw exception;
        }

        return audioFile;
    }

    private byte[] requestAudio(String narration) {

        Map<String, Object> voiceSettings = Map.of(
                "stability", 0.5,
                "similarity_boost", 0.75,
                "style", 0.2,
                "use_speaker_boost", true,
                "speed", 1.0
        );

        Map<String, Object> requestBody = Map.of(
                "text", narration,
                "model_id", modelId,
                "voice_settings", voiceSettings
        );

        try {

            return client.post()
                    .uri(builder -> builder
                            .path("/v1/text-to-speech/{voiceId}")
                            .queryParam(
                                    "output_format",
                                    "mp3_44100_128"
                            )
                            .build(voiceId)
                    )
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(
                            MediaType.parseMediaType("audio/mpeg")
                    )
                    .body(requestBody)
                    .retrieve()
                    .body(byte[].class);

        } catch (RestClientResponseException exception) {

            int status = exception
                    .getStatusCode()
                    .value();

            LOGGER.error(
                    "ElevenLabs API returned HTTP {}",
                    status
            );

            if (status == 429) {
                throw new IllegalStateException(
                        "ElevenLabs rate limit exceeded"
                );
            }

            if (status == 401 || status == 403) {
                throw new IllegalStateException(
                        "ElevenLabs authorization, subscription "
                                + "or quota restriction"
                );
            }

            throw new IllegalStateException(
                    "ElevenLabs generation failed: HTTP "
                            + status
            );

        } catch (RestClientException exception) {
            throw new IllegalStateException(
                    "Could not communicate with ElevenLabs API"
            );
        }
    }

    private void validateNarration(String narration) {

        if (narration.isBlank()) {
            throw new IllegalArgumentException(
                    "Narration cannot be empty"
            );
        }

        if (narration.length() > maxCharacters) {
            throw new IllegalArgumentException(
                    "Narration exceeds character limit: "
                            + maxCharacters
            );
        }
    }
}

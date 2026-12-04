
package com.darkstudio.integration.narration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ElevenLabsResponse(

        @JsonProperty("audio_base64")
        String audioBase64,

        Alignment alignment,

        @JsonProperty("normalized_alignment")
        Alignment normalizedAlignment

) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Alignment(

            List<String> characters,

            @JsonProperty("character_start_times_seconds")
            List<Double> characterStartTimesSeconds,

            @JsonProperty("character_end_times_seconds")
            List<Double> characterEndTimesSeconds

    ) {
    }
}


package com.darkstudio.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.stream.Collectors;

public record VideoScriptRequest(

        @NotBlank
        @Size(max = 200)
        String title,

        @NotBlank
        @Size(max = 20)
        String language,

        @Size(max = 2000)
        String description,

        @Size(max = 15)
        List<@NotBlank String> hashtags,

        @NotNull
        MusicMood musicMood,

        @NotNull
        @Size(min = 1, max = 10)
        List<@NotNull @Valid Scene> scenes

) {

    public String narrationText() {
        return scenes.stream().map(Scene::narration).map(String::strip)
                .collect(Collectors.joining(" "));
    }

    public record Scene(

            @NotBlank
            @Size(max = 1000)
            String narration,

            @NotNull
            @Size(min = 1, max = 5)
            List<@NotBlank @Size(max = 100) String> mediaKeywords,

            @NotNull
            Effect effect

    ) {
    }

    public enum Effect {

        ZOOM_IN,
        ZOOM_OUT,
        STATIC

    }

    public enum MusicMood {

        MYSTERIOUS,
        CINEMATIC,
        INSPIRATIONAL,
        DRAMATIC,
        CALM

    }
}

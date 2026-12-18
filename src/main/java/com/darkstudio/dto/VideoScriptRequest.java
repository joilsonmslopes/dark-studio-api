
package com.darkstudio.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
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

    @JsonIgnore
    @AssertTrue(message = "The first scene cannot have an incoming transition")
    public boolean isFirstSceneValid() {
        if (scenes == null || scenes.isEmpty() || scenes.getFirst() == null) return true;
        return scenes.getFirst().transition() == null || scenes.getFirst().transition() == Transition.CUT;
    }

    public record Scene(

            @NotBlank
            @Size(max = 1000)
            String narration,

            @NotNull
            @Size(min = 1, max = 5)
            List<@NotBlank @Size(max = 100) String> mediaKeywords,

            @NotNull
            Effect effect,

            Transition transition,

            @DecimalMin("0.1")
            @DecimalMax("1.5")
            Double transitionDuration

    ) {
        public Scene(String narration, List<String> mediaKeywords, Effect effect) {
            this(narration, mediaKeywords, effect, null, null);
        }

        @JsonIgnore
        @AssertTrue(message = "Duration requires a transition other than CUT")
        public boolean isTransitionValid() {
            return transitionDuration == null || (transition != null && transition != Transition.CUT);
        }
    }

    public enum Transition {
        CUT, FADE, FADE_BLACK, DISSOLVE, AUTO;

        // Numeric ordinals are not part of the public JSON contract.
        @JsonCreator
        public static Transition fromValue(String value) {
            return valueOf(value);
        }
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

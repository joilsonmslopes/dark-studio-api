package com.darkstudio.engine;

import com.darkstudio.dto.VideoScriptRequest;
import com.darkstudio.dto.VideoScriptRequest.Transition;
import com.darkstudio.integration.narration.ElevenLabsResponse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SceneTimeline {

    private SceneTimeline() {}

    public record SceneTiming(int frames, VideoScriptRequest.Effect effect,
                              Transition transition, int transitionFrames) {}

    private static Transition automatic(VideoScriptRequest.MusicMood mood, int index) {
        return switch (mood) {
            case MYSTERIOUS -> index % 2 == 1 ? Transition.DISSOLVE : Transition.FADE_BLACK;
            case CINEMATIC -> index % 2 == 1 ? Transition.FADE : Transition.CUT;
            case DRAMATIC -> index % 2 == 1 ? Transition.CUT : Transition.FADE_BLACK;
            case INSPIRATIONAL, CALM -> Transition.FADE;
        };
    }

    public static List<SceneTiming> build(
            VideoScriptRequest script,
            ElevenLabsResponse.Alignment alignment,
            double duration,
            int fps
    ) {

        validateAlignment(alignment);

        if (!Double.isFinite(duration)
                || duration <= 0
                || fps <= 0) {

            throw new IllegalArgumentException(
                    "Invalid duration or FPS"
            );
        }

        double requestedFrames = Math.ceil(duration * fps);

        if (requestedFrames > Integer.MAX_VALUE
                || requestedFrames < script.scenes().size()) {

            throw new IllegalStateException(
                    "Invalid total frame count"
            );
        }

        int totalFrames = (int) requestedFrames;

        var characters = alignment.characters();

        var starts = alignment.characterStartTimesSeconds();

        var ends = alignment.characterEndTimesSeconds();

        StringBuilder alignedText = new StringBuilder();

        Map<Integer, Double> startByOffset = new HashMap<>();

        double previousStart = 0;

        double previousEnd = 0;

        for (int i = 0; i < characters.size(); i++) {

            String character = characters.get(i);

            Double start = starts.get(i);

            Double end = ends.get(i);

            if (character == null
                    || character.isEmpty()
                    || start == null
                    || end == null
                    || !Double.isFinite(start)
                    || !Double.isFinite(end)
                    || start < previousStart
                    || end < previousEnd
                    || end < start) {

                throw new IllegalStateException(
                        "Invalid alignment at index: " + i
                );
            }

            startByOffset.put(
                    alignedText.length(),
                    start
            );

            alignedText.append(character);

            previousStart = start;

            previousEnd = end;
        }

        if (previousEnd > duration + 0.15) {
            throw new IllegalStateException(
                    "Alignment exceeds audio duration"
            );
        }

        String expectedText = script.narrationText();

        if (!expectedText.contentEquals(alignedText)) {
            throw new IllegalStateException(
                    "Alignment does not match script"
            );
        }

        List<SceneTiming> timeline = new ArrayList<>();

        int offset = 0;

        int previousFrame = 0;

        for (int i = 0; i < script.scenes().size(); i++) {

            var scene = script.scenes().get(i);

            offset += scene.narration().strip().length();

            int nextFrame;

            if (i == script.scenes().size() - 1) {

                nextFrame = totalFrames;

            } else {

                // Account for the space between scenes.
                offset++;

                Double nextStart = startByOffset.get(offset);

                if (nextStart == null) {

                    throw new IllegalStateException(
                            "Scene boundary not found"
                    );
                }

                nextFrame = (int) Math.round(
                        nextStart * fps
                );
            }

            if (nextFrame <= previousFrame
                    || nextFrame > totalFrames) {

                throw new IllegalStateException(
                        "Invalid scene duration: " + (i + 1)
                );
            }

            int sceneFrames = nextFrame - previousFrame;

            Transition transition = scene.transition();
            if (i == 0 || transition == null) transition = Transition.CUT;
            if (transition == Transition.AUTO) transition = automatic(script.musicMood(), i);
            int overlap = 0;
            if (transition != Transition.CUT) {
                double seconds = scene.transitionDuration() != null ? scene.transitionDuration()
                        : transition == Transition.FADE_BLACK ? 0.6 : 0.5;
                // Leave room for both neighboring blends even on very short scenes.
                int limit = Math.min(timeline.getLast().frames(), sceneFrames) - 1;
                overlap = Math.min(limit, (int) Math.round(seconds * fps));
                if (overlap < 2) {
                    transition = Transition.CUT;
                    overlap = 0;
                }
            }
            timeline.add(new SceneTiming(sceneFrames, scene.effect(), transition, overlap));

            previousFrame = nextFrame;
        }

        return List.copyOf(timeline);
    }

    private static void validateAlignment(ElevenLabsResponse.Alignment alignment) {

        if (alignment == null
                || alignment.characters() == null
                || alignment.characterStartTimesSeconds() == null
                || alignment.characterEndTimesSeconds() == null) {

            throw new IllegalStateException(
                    "Alignment is missing"
            );
        }

        int size = alignment.characters().size();

        if (size == 0
                || size != alignment.characterStartTimesSeconds().size()
                || size != alignment.characterEndTimesSeconds().size()) {

            throw new IllegalStateException(
                    "Invalid alignment size"
            );
        }
    }
}

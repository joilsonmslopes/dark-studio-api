package com.darkstudio.engine;

import com.darkstudio.dto.VideoScriptRequest;
import com.darkstudio.dto.VideoScriptRequest.*;
import com.darkstudio.integration.narration.ElevenLabsResponse.Alignment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static com.darkstudio.dto.VideoScriptRequest.Transition.*;
import static org.junit.jupiter.api.Assertions.*;

class SceneTransitionTest {
    private static Scene scene(Transition type, Double seconds) {
        return new Scene("A", List.of("sea"), Effect.STATIC, type, seconds);
    }

    private static List<SceneTimeline.SceneTiming> plan(MusicMood mood, Scene second, Scene third, double start) {
        var script = new VideoScriptRequest("Test", "pt-BR", null, null, mood,
                List.of(scene(null, null), second, third));
        var starts = List.of(0.0, 0.01, start, start + 0.01, 2.0);
        return SceneTimeline.build(script, new Alignment(List.of("A", " ", "A", " ", "A"), starts, starts), 3, 30);
    }

    @Test
    void oldScriptsKeepCutsAndOriginalFrameCounts() {
        var timeline = plan(MusicMood.CALM, scene(null, null), scene(CUT, null), 1);
        assertTrue(timeline.stream().allMatch(s -> s.frames() == 30 && s.transitionFrames() == 0));
        assertEquals("[v0][v1][v2]concat=n=3:v=1:a=0[merged];", VideoRenderer.mergeScenes(timeline, false));
    }

    @Test
    void offsetsStayCenteredAfterCutsAndOddOverlaps() {
        var timeline = plan(MusicMood.CALM, scene(FADE, null), scene(FADE_BLACK, null), 1);
        String graph = VideoRenderer.mergeScenes(timeline, true);
        assertTrue(graph.contains("transition=fade:duration=0.500000:offset=0.766667"));
        assertTrue(graph.contains("transition=fadeblack:duration=0.600000:offset=1.700000"));
        assertEquals(90, timeline.stream().mapToInt(SceneTimeline.SceneTiming::frames).sum());
        var mixed = plan(MusicMood.CINEMATIC, scene(CUT, null), scene(DISSOLVE, 0.4), 1);
        String cut = VideoRenderer.mergeScenes(mixed, true);
        assertTrue(cut.contains("settb=1/30,setpts=N"));
        assertTrue(cut.contains("transition=dissolve:duration=0.400000:offset=1.800000"));
    }

    @Test
    void mixedFiltersKeepEveryFrameAndBlendAtTheBoundary(@TempDir Path temp) throws Exception {
        var timeline = plan(MusicMood.CALM, scene(CUT, null), scene(FADE, 0.4), 1);
        Path raw = temp.resolve("frames.gray");
        String graph = "color=black:s=16x16:r=30,trim=end_frame=30,format=yuv444p[v0];"
                + "color=white:s=16x16:r=30,trim=end_frame=36,format=yuv444p[v1];"
                + "color=black:s=16x16:r=30,trim=end_frame=36,format=yuv444p[v2];"
                + VideoRenderer.mergeScenes(timeline, true) + "[merged]format=gray[out]";
        Process process = new ProcessBuilder("ffmpeg", "-nostdin", "-v", "error",
                "-filter_complex", graph, "-map", "[out]", "-f", "rawvideo", raw.toString())
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        MediaProcess.await(process, "FFmpeg", Duration.ofSeconds(10));
        byte[] frames = Files.readAllBytes(raw);
        assertEquals(90 * 256, frames.length);
        assertTrue(Byte.toUnsignedInt(frames[29 * 256]) < 30);
        assertTrue(Byte.toUnsignedInt(frames[30 * 256]) > 225);
        int midpoint = Byte.toUnsignedInt(frames[60 * 256]);
        assertTrue(midpoint > 90 && midpoint < 170);
        assertTrue(Byte.toUnsignedInt(frames[89 * 256]) < 30);
    }

    @Test
    void resolvesAutoAndLimitsShortTransitions() {
        for (var mood : MusicMood.values()) {
            var timeline = plan(mood, scene(AUTO, null), scene(AUTO, null), 1);
            assertEquals(timeline, plan(mood, scene(AUTO, null), scene(AUTO, null), 1));
            assertTrue(timeline.stream().noneMatch(s -> s.transition() == AUTO));
        }
        var mystery = plan(MusicMood.MYSTERIOUS, scene(AUTO, null), scene(AUTO, null), 1);
        assertEquals(DISSOLVE, mystery.get(1).transition());
        assertEquals(FADE_BLACK, mystery.get(2).transition());
        var shortScene = plan(MusicMood.CALM, scene(FADE, 1.5), scene(FADE, 1.5), 0.2);
        assertEquals(5, shortScene.get(1).transitionFrames());
        assertEquals(29, shortScene.get(2).transitionFrames());
        assertEquals(CUT, plan(MusicMood.CALM, scene(FADE, null), scene(CUT, null), 0.04).get(1).transition());
    }
}

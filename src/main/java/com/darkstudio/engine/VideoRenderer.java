package com.darkstudio.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class VideoRenderer {

    public static final int FPS = 30;
    private static final int WIDTH = 1080;
    private static final int HEIGHT = 1920;

    private static final double ZOOM = 0.15;

    public static void render(
            List<Path> scenes,
            Path narration,
            Path music,
            Path output,
            List<SceneTimeline.SceneTiming> timeline,
            Path subtitles
    ) throws IOException, InterruptedException {
        if (subtitles == null
                || !Files.isRegularFile(subtitles)) {

            throw new IllegalArgumentException(
                    "Subtitle file not found"
            );
        }

        Path subtitleFile = subtitles
                .toAbsolutePath()
                .normalize();

        if (!"captions.ass".equals(
                subtitleFile.getFileName().toString()
        )) {

            throw new IllegalArgumentException(
                    "Unexpected subtitle filename"
            );
        }

        if (scenes == null || scenes.isEmpty()) {
            throw new IllegalArgumentException(
                    "At least one image is required"
            );
        }

        for (Path scene : scenes) {
            if (!Files.isRegularFile(scene)) {
                throw new IllegalArgumentException(
                        "Image not found"
                );
            }
        }

        double duration = MediaProbe.getDuration(
                narration.toString()
        );

        long frameCount = (long) Math.ceil(duration * FPS);

        if (frameCount < scenes.size()
                || frameCount > Integer.MAX_VALUE) {

            throw new IllegalArgumentException(
                    "Duration is incompatible with scene count"
            );
        }

        int totalFrames = (int) frameCount;

        if (timeline == null
                || timeline.size() != scenes.size()
                || timeline.stream().anyMatch(t -> t.frames() <= 0)
                || timeline.stream()
                .mapToLong(SceneTimeline.SceneTiming::frames)
                .sum() != totalFrames) {

            throw new IllegalArgumentException(
                    "Invalid scene timeline"
            );
        }

        double videoDuration = totalFrames / (double) FPS;

        System.out.printf(
                Locale.ROOT,
                "Narration: %.3fs | Video: %.3fs | Scenes: %d%n",
                duration,
                videoDuration,
                scenes.size()
        );

        Path target = output.toAbsolutePath().normalize();

        Files.createDirectories(target.getParent());

        Path temporary = Files.createTempFile(
                target.getParent(),
                ".dark-render-",
                ".mp4"
        );

        try {
            List<String> command = new ArrayList<>(
                    List.of(
                            "ffmpeg",
                            "-nostdin",
                            "-y",
                            "-filter_complex_threads",
                            "1"
                    )
            );

            StringBuilder filters = new StringBuilder();
            boolean blending = timeline.stream().anyMatch(scene -> scene.transitionFrames() > 0);


            for (int i = 0; i < scenes.size(); i++) {

                command.addAll(List.of(
                        "-i",
                        scenes.get(i)
                                .toAbsolutePath()
                                .toString()
                ));

                var timing = timeline.get(i);

                int next = i + 1 < timeline.size() ? timeline.get(i + 1).transitionFrames() : 0;
                // Start this image early and extend its tail around the original boundaries.
                int frames = timing.frames() + timing.transitionFrames() / 2 + next - next / 2;
                String zoom = buildZoomExpression(timing, frames);

                String label = "v" + i;

                filters.append(String.format(
                        Locale.ROOT,
                        "[%d:v]scale=%d:%d:"
                                + "force_original_aspect_ratio=increase,"
                                + "crop=%d:%d,setsar=1,"
                                + "zoompan=z='%s':"
                                + "x='iw/2-iw/zoom/2':"
                                + "y='ih/2-ih/zoom/2':"
                                + "d=%d:s=%dx%d:fps=%d,"
                                + "scale=%d:%d:out_range=tv,"
                                + "format=%s,setsar=1[%s];",
                        i,
                        WIDTH * 2,
                        HEIGHT * 2,
                        WIDTH * 2,
                        HEIGHT * 2,
                        zoom,
                        frames,
                        WIDTH,
                        HEIGHT,
                        FPS,
                        WIDTH,
                        HEIGHT,
                        blending ? "yuv444p" : "yuv420p",
                        label
                ));

                System.out.printf(
                        Locale.ROOT,
                        "Scene %d: %d frames (%.3fs) | Effect: %s%n",
                        i + 1,
                        frames,
                        frames / (double) FPS,
                        timing.effect()
                );
            }


            filters.append(mergeScenes(timeline, blending));

            filters.append(
                    "[merged]ass=filename=captions.ass[vout];"
            );

            int voiceIndex = scenes.size();

            command.addAll(List.of(
                    "-i",
                    narration.toAbsolutePath().toString()
            ));

            if (music != null) {
                command.addAll(List.of("-stream_loop", "-1", "-i", music.toAbsolutePath().toString()));
            }
            filters.append(AudioMixFilter.build(voiceIndex, music != null, videoDuration));

            command.addAll(List.of(
                    "-filter_complex",
                    filters.toString(),
                    "-map",
                    "[vout]",
                    "-map",
                    "[aout]",
                    "-c:v",
                    "libx264",
                    "-threads",
                    "4",
                    "-preset",
                    "fast",
                    "-crf",
                    "23",
                    "-pix_fmt",
                    "yuv420p",
                    "-c:a",
                    "aac",
                    "-b:a",
                    "192k",
                    "-ac",
                    "2",
                    "-ar",
                    "44100",
                    "-t",
                    String.format(
                            Locale.ROOT,
                            "%.6f",
                            videoDuration
                    ),
                    "-movflags",
                    "+faststart",
                    temporary.toString()
            ));

            run(command, subtitleFile.getParent());

            double actual = MediaProbe.getDuration(
                    temporary.toString()
            );

            if (Math.abs(actual - videoDuration) > 0.15) {
                throw new IllegalStateException(
                        "Unexpected output duration: " + actual
                );
            }

            Files.move(
                    temporary,
                    target,
                    StandardCopyOption.REPLACE_EXISTING
            );

            System.out.printf(
                    Locale.ROOT,
                    "Completed (%.3fs)%n",
                    actual
            );

        } finally {
            Files.deleteIfExists(temporary);
        }
    }


    private static void run(
            List<String> command,
            Path workingDirectory
    ) throws IOException, InterruptedException {

        Process process = new ProcessBuilder(command)
                .directory(
                        workingDirectory.toFile()
                )
                .redirectErrorStream(true)
                .redirectOutput(
                        ProcessBuilder.Redirect.DISCARD
                )
                .start();

        MediaProcess.await(process, "FFmpeg", Duration.ofMinutes(15));
    }


    static String mergeScenes(List<SceneTimeline.SceneTiming> timeline, boolean blending) {
        var graph = new StringBuilder();
        if (!blending) {
            for (int i = 0; i < timeline.size(); i++) graph.append("[v").append(i).append("]");
            return graph.append("concat=n=").append(timeline.size()).append(":v=1:a=0[merged];").toString();
        }
        int boundary = 0;
        String previous = "v0";
        for (int i = 1; i < timeline.size(); i++) {
            boundary += timeline.get(i - 1).frames();
            var scene = timeline.get(i);
            int overlap = scene.transitionFrames();
            graph.append("[").append(previous).append("][v").append(i).append("]");
            if (overlap == 0) {
                // concat outputs microsecond timestamps. Restore the zoompan time base for xfade.
                graph.append("concat=n=2:v=1:a=0,settb=1/").append(FPS).append(",setpts=N");
            } else {
                String name = switch (scene.transition()) {
                    case FADE -> "fade";
                    case FADE_BLACK -> "fadeblack";
                    case DISSOLVE -> "dissolve";
                    default -> throw new IllegalStateException("Unresolved transition");
                };
                graph.append(String.format(Locale.ROOT, "xfade=transition=%s:duration=%.6f:offset=%.6f",
                        name, overlap / (double) FPS, (boundary - overlap / 2) / (double) FPS));
            }
            previous = i == timeline.size() - 1 ? "merged" : "mix" + i;
            graph.append("[").append(previous).append("];");
        }
        return graph.toString();
    }


    private static String buildZoomExpression(SceneTimeline.SceneTiming timing, int frames) {

        int denominator = Math.max(
                1,
                frames - 1
        );

        return switch (timing.effect()) {

            case ZOOM_IN -> String.format(
                    Locale.ROOT,
                    "1+%.6f*on/%d",
                    ZOOM,
                    denominator
            );

            case ZOOM_OUT -> String.format(
                    Locale.ROOT,
                    "1+%.6f*(1-on/%d)",
                    ZOOM,
                    denominator
            );

            case STATIC -> "1";
        };
    }

}

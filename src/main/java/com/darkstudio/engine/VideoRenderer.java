package com.darkstudio.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class VideoRenderer {

    public static final int FPS = 30;
    private static final int WIDTH = 1080;
    private static final int HEIGHT = 1920;

    private static final double ZOOM = 0.15;
    private static final double VOICE_VOLUME = 0.9;
    private static final double MUSIC_VOLUME = 0.12;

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
                        "Image not found: " + scene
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
            StringBuilder labels = new StringBuilder();


            for (int i = 0; i < scenes.size(); i++) {

                command.addAll(List.of(
                        "-i",
                        scenes.get(i)
                                .toAbsolutePath()
                                .toString()
                ));

                var timing = timeline.get(i);

                int frames = timing.frames();

                String zoom = buildZoomExpression(timing);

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
                                + "format=yuv420p,setsar=1[%s];",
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
                        label
                ));

                labels.append('[')
                        .append(label)
                        .append(']');

                System.out.printf(
                        Locale.ROOT,
                        "Scene %d: %d frames (%.3fs) | Effect: %s%n",
                        i + 1,
                        frames,
                        frames / (double) FPS,
                        timing.effect()
                );
            }


            filters.append(labels)
                    .append("concat=n=")
                    .append(scenes.size())
                    .append(":v=1:a=0[merged];");

            filters.append(
                    "[merged]ass=filename=captions.ass[vout];"
            );

            int voiceIndex = scenes.size();

            command.addAll(List.of(
                    "-i",
                    narration.toAbsolutePath().toString()
            ));

            filters.append(String.format(
                    Locale.ROOT,
                    "[%d:a]volume=%.3f,apad",
                    voiceIndex,
                    VOICE_VOLUME
            ));

            if (music != null) {

                command.addAll(List.of(
                        "-stream_loop",
                        "-1",
                        "-i",
                        music.toAbsolutePath().toString()
                ));

                double fade = Math.min(2.0, videoDuration);

                filters.append(String.format(
                        Locale.ROOT,
                        "[voice];"
                                + "[%d:a]volume=%.3f,"
                                + "afade=t=out:st=%.6f:d=%.6f[music];"
                                + "[voice][music]"
                                + "amix=inputs=2:duration=longest:"
                                + "normalize=0,"
                                + "alimiter=limit=0.95:level=0[aout]",
                        voiceIndex + 1,
                        MUSIC_VOLUME,
                        videoDuration - fade,
                        fade
                ));

            } else {

                filters.append(
                        ",alimiter=limit=0.95:level=0[aout]"
                );
            }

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
                    "Completed: %s (%.3fs)%n",
                    target,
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
                        ProcessBuilder.Redirect.INHERIT
                )
                .start();

        try {
            int exitCode = process.waitFor();

            if (exitCode != 0) {
                throw new IllegalStateException(
                        "FFmpeg execution failed with exit code: "
                                + exitCode
                );
            }

        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }


    private static boolean isImage(Path file) {

        String name = file.getFileName()
                .toString()
                .toLowerCase(Locale.ROOT);

        return name.endsWith(".jpg")
                || name.endsWith(".jpeg")
                || name.endsWith(".png");
    }


    private static String buildZoomExpression(SceneTimeline.SceneTiming timing) {

        int denominator = Math.max(
                1,
                timing.frames() - 1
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

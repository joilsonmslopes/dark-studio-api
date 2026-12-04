package com.darkstudio.engine;

import com.darkstudio.integration.narration.ElevenLabsResponse.Alignment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AssSubtitleGenerator {

    private static final int MAX_WORDS = 4;

    private static final int MAX_CHARACTERS = 24;

    private static final double MAX_PAUSE = 0.35;

    private static final String HEADER = """
            [Script Info]
            ScriptType: v4.00+
            PlayResX: 1080
            PlayResY: 1920
            WrapStyle: 0
            ScaledBorderAndShadow: yes

            [V4+ Styles]
            Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
            Style: Default,Arial,68,&H00FFFFFF,&H0000FFFF,&H00000000,&H80000000,-1,0,0,0,100,100,0,0,1,5,2,2,100,100,430,1

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            """;

    private AssSubtitleGenerator() {
    }

    private record Word(
            String text,
            double start,
            double end
    ) {
    }

    public static Path generate(Alignment alignment, Path directory) throws IOException {

        List<Word> words = extractWords(alignment);

        List<List<Word>> groups = groupWords(words);

        StringBuilder ass = new StringBuilder(HEADER);

        for (List<Word> group : groups) {

            appendGroup(ass, group);
        }

        Files.createDirectories(directory);

        Path file = directory.resolve(
                "captions.ass"
        );

        Files.writeString(
                file,
                ass,
                StandardCharsets.UTF_8
        );

        return file;
    }

    private static List<Word> extractWords(
            Alignment alignment
    ) {

        if (alignment == null
                || alignment.characters() == null
                || alignment.characterStartTimesSeconds() == null
                || alignment.characterEndTimesSeconds() == null) {

            throw new IllegalArgumentException(
                    "Missing alignment"
            );
        }

        var chars = alignment.characters();

        var starts = alignment.characterStartTimesSeconds();

        var ends = alignment.characterEndTimesSeconds();

        if (chars.isEmpty()
                || chars.size() != starts.size()
                || chars.size() != ends.size()) {

            throw new IllegalArgumentException(
                    "Invalid alignment size"
            );
        }

        List<Word> words = new ArrayList<>();

        StringBuilder text = new StringBuilder();

        double wordStart = 0;

        double wordEnd = 0;

        double previousStart = 0;

        double previousEnd = 0;

        for (int i = 0; i < chars.size(); i++) {

            String token = chars.get(i);

            Double start = starts.get(i);

            Double end = ends.get(i);

            if (token == null
                    || token.isEmpty()
                    || start == null
                    || end == null
                    || !Double.isFinite(start)
                    || !Double.isFinite(end)
                    || start < previousStart
                    || end < previousEnd
                    || end < start) {

                throw new IllegalArgumentException(
                        "Invalid timestamp: " + i
                );
            }

            previousStart = start;

            previousEnd = end;

            for (int cp : token.codePoints().toArray()) {

                if (Character.isWhitespace(cp)
                        || Character.isSpaceChar(cp)) {

                    if (!text.isEmpty()) {

                        words.add(
                                new Word(
                                        text.toString(),
                                        wordStart,
                                        wordEnd
                                )
                        );

                        text.setLength(0);
                    }

                } else {

                    if (text.isEmpty()) {

                        wordStart = start;
                    }

                    text.appendCodePoint(cp);

                    wordEnd = end;
                }
            }
        }

        if (!text.isEmpty()) {

            words.add(
                    new Word(
                            text.toString(),
                            wordStart,
                            wordEnd
                    )
            );
        }

        if (words.isEmpty()) {

            throw new IllegalArgumentException(
                    "No words"
            );
        }

        return words;
    }

    private static List<List<Word>> groupWords(List<Word> words) {

        List<List<Word>> groups = new ArrayList<>();

        List<Word> current = new ArrayList<>();

        int length = 0;

        for (Word word : words) {

            int wordLength = word.text()
                    .toUpperCase(Locale.ROOT)
                    .length();

            if (!current.isEmpty()) {

                Word previous = current.getLast();

                if (current.size() >= MAX_WORDS
                        || length + 1 + wordLength > MAX_CHARACTERS
                        || word.start() - previous.end() > MAX_PAUSE
                        || previous.text().matches(".*[.!?;:]$")) {

                    groups.add(
                            List.copyOf(current)
                    );

                    current.clear();

                    length = 0;
                }
            }

            length += (current.isEmpty() ? 0 : 1)
                    + wordLength;

            current.add(word);
        }

        if (!current.isEmpty()) {

            groups.add(
                    List.copyOf(current)
            );
        }

        return groups;
    }

    private static void appendGroup(
            StringBuilder ass,
            List<Word> group
    ) {

        for (int i = 0; i < group.size(); i++) {

            Word word = group.get(i);

            double end = i + 1 < group.size()
                    ? group.get(i + 1).start()
                    : word.end();

            long startCs = Math.round(
                    word.start() * 100
            );

            long endCs = Math.round(
                    end * 100
            );

            if (endCs <= startCs) {

                continue;
            }

            StringBuilder line = new StringBuilder();

            for (int j = 0; j < group.size(); j++) {

                if (j > 0) {

                    line.append(' ');
                }

                String text = safeText(
                        group.get(j).text()
                );

                if (i == j) {

                    line.append("{\\1c&H00FFFF&}")
                            .append(text)
                            .append("{\\1c&HFFFFFF&}");

                } else {

                    line.append(text);
                }
            }

            ass.append("Dialogue: 0,")
                    .append(timestamp(startCs))
                    .append(',')
                    .append(timestamp(endCs))
                    .append(",Default,,0,0,0,,")
                    .append(line)
                    .append('\n');
        }
    }

    private static String safeText(
            String text
    ) {

        return text.toUpperCase(Locale.ROOT)
                .replace('\\', '＼')
                .replace('{', '｛')
                .replace('}', '｝');
    }

    private static String timestamp(long cs) {

        return String.format(
                Locale.ROOT,
                "%d:%02d:%02d.%02d",
                cs / 360000,
                (cs / 6000) % 60,
                (cs / 100) % 60,
                cs % 100
        );
    }
}

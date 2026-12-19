package com.darkstudio.service;

import com.darkstudio.dto.VideoScriptRequest.MusicMood;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class MusicLibrary {
    private final Path root;
    private final ObjectMapper mapper;

    public MusicLibrary(@Value("${dark-studio.assets-dir}") String assets, ObjectMapper mapper) {
        this.root = Path.of(assets).resolve("audio/music");
        this.mapper = mapper;
    }

    public Optional<Path> select(UUID id, MusicMood mood, Path workspace)
            throws IOException, InterruptedException {
        if (mood == null || Files.exists(workspace.resolve("music/no-track"))) {
            return Optional.empty();
        }
        String category = mood.name().toLowerCase(Locale.ROOT);
        Path saved = workspace.resolve("music").resolve(category);
        Path audio = saved.resolve("background.mp3");
        Path credits = saved.resolve("credits.json");
        if (readCredits(credits).isPresent() && playable(audio)) {
            return Optional.of(audio);
        }

        Path directory = root.resolve(category);
        if (!Files.isDirectory(directory)) {
            return Optional.empty();
        }
        List<Path> tracks;
        try (var files = Files.list(directory)) {
            tracks = files.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp3"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
        }
        if (tracks.isEmpty()) {
            return Optional.empty();
        }

        int first = Math.floorMod(id.hashCode(), tracks.size());
        for (int i = 0; i < tracks.size(); i++) {
            Path track = tracks.get((first + i) % tracks.size());
            String name = track.getFileName().toString();
            var metadata = readCredits(track.resolveSibling(name.substring(0, name.length() - 4) + ".json"));
            if (metadata.isEmpty() || !playable(track)) {
                continue;
            }

            Files.createDirectories(saved);
            // Publish credits last so an interrupted copy cannot reuse stale attribution.
            Files.deleteIfExists(credits);
            Files.copy(track, audio, StandardCopyOption.REPLACE_EXISTING);
            mapper.writerWithDefaultPrettyPrinter().writeValue(credits.toFile(), metadata.get());
            return Optional.of(audio);
        }
        return Optional.empty();
    }

    private record Credits(String title, String author, String sourceUrl, String license) {}

    private Optional<Credits> readCredits(Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            JsonNode data = mapper.readTree(file.toFile());
            for (String key : List.of("title", "author", "sourceUrl", "license")) {
                if (!data.path(key).isTextual() || data.path(key).asText().isBlank()) {
                    return Optional.empty();
                }
            }
            URI source = URI.create(data.get("sourceUrl").asText());
            if (source.getHost() == null || source.getUserInfo() != null
                    || !("https".equalsIgnoreCase(source.getScheme())
                    || "http".equalsIgnoreCase(source.getScheme()))) {
                return Optional.empty();
            }
            return Optional.of(new Credits(data.get("title").asText(), data.get("author").asText(),
                    source.toString(), data.get("license").asText()));
        } catch (IOException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    private static boolean playable(Path audio) throws IOException, InterruptedException {
        if (!Files.isRegularFile(audio)) {
            return false;
        }
        // A duration alone does not guarantee the MP3 can be decoded.
        Process check = new ProcessBuilder("ffmpeg", "-nostdin", "-v", "error", "-xerror",
                "-f", "mp3", "-i", audio.toAbsolutePath().toString(), "-map", "0:a:0",
                "-abort_on", "empty_output", "-f", "null", "-")
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        try {
            return check.waitFor(30, TimeUnit.SECONDS) && check.exitValue() == 0;
        } finally {
            if (check.isAlive()) {
                check.destroyForcibly();
            }
        }
    }
}

package com.darkstudio.service;

import com.darkstudio.dto.VideoScriptRequest.MusicMood;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MusicLibraryTest {
    @TempDir Path temp;
    private final ObjectMapper mapper = new ObjectMapper();
    private final UUID id = new UUID(0, 0);
    private static final String JSON = """
            {"title":"Demo","author":"Artist","sourceUrl":"https://example.org/demo",
             "license":"Test","extra":"ignored"}
            """;

    private Path tone(Path dir, String name, int frequency) throws Exception {
        Files.createDirectories(dir);
        Path file = dir.resolve(name + ".mp3");
        assertEquals(0, new ProcessBuilder("ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi",
                "-i", "sine=frequency=" + frequency + ":duration=0.3", file.toString()).start().waitFor());
        Files.writeString(dir.resolve(name + ".json"), JSON.replace("Demo", name));
        return file;
    }

    @Test
    void selectsByStableOrderAndReusesSavedPairWithoutLibrary() throws Exception {
        var library = new MusicLibrary(temp.toString(), mapper);
        Path dir = temp.resolve("audio/music/calm");
        Path second = tone(dir, "b", 330);
        Path first = tone(dir, "a", 440);
        Path job = temp.resolve("job");
        Path saved = library.select(id, MusicMood.CALM, job).orElseThrow();
        assertEquals(-1, Files.mismatch(first, saved));
        assertEquals(-1, Files.mismatch(saved,
                library.select(id, MusicMood.CALM, temp.resolve("copy")).orElseThrow()));
        assertEquals(-1, Files.mismatch(second,
                library.select(new UUID(0, 1), MusicMood.CALM, temp.resolve("other")).orElseThrow()));
        var credits = mapper.readTree(saved.resolveSibling("credits.json").toFile());
        assertEquals("a", credits.get("title").asText());
        assertEquals(4, credits.size());
        Files.delete(first);
        Files.delete(second);
        assertEquals(saved, library.select(id, MusicMood.CALM, job).orElseThrow());
        assertTrue(library.select(id, MusicMood.DRAMATIC, job).isEmpty());
    }

    @Test
    void skipsInvalidTracksAndRecoversIncompleteWorkspace() throws Exception {
        var library = new MusicLibrary(temp.toString(), mapper);
        Path dir = Files.createDirectories(temp.resolve("audio/music/calm"));
        Path job = temp.resolve("job");
        assertTrue(library.select(id, MusicMood.CALM, job).isEmpty());
        Files.writeString(dir.resolve("a.mp3"), "not audio");
        Files.writeString(dir.resolve("a.json"), JSON);
        Path track = tone(dir, "b", 440);
        for (String invalid : new String[]{"{", "{}", JSON.replace("Artist", " "),
                JSON.replace("https://example.org/demo", "invalid"), JSON.replace("\"Test\"", "123")}) {
            Files.writeString(dir.resolve("b.json"), invalid);
            assertTrue(library.select(id, MusicMood.CALM, job).isEmpty());
        }
        Files.writeString(dir.resolve("b.json"), JSON);
        Path saved = library.select(id, MusicMood.CALM, job).orElseThrow();
        assertEquals(-1, Files.mismatch(track, saved));
        Files.writeString(saved, "broken");
        assertEquals(-1, Files.mismatch(track, library.select(id, MusicMood.CALM, job).orElseThrow()));
    }
}

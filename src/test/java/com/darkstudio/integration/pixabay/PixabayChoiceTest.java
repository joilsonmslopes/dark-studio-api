package com.darkstudio.integration.pixabay;

import com.darkstudio.dto.VideoScriptRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PixabayChoiceTest {
    @Test
    void ranksGenerationAndReviewConsistentlyBeforeLimitingChoices(@TempDir Path temp) throws Exception {
        var mapper = new ObjectMapper();
        var provider = new PixabayMediaProvider("offline-test", temp.toString(), mapper);
        String key = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest("café mar|vertical|photo|safesearch=true|10".getBytes(StandardCharsets.UTF_8)));
        Files.writeString(Files.createDirectory(temp.resolve("search")).resolve(key + ".json"), """
                {"hits":[
                  {"id":1,"webformatURL":"https://cdn.pixabay.com/1.jpg","tags":"marina"},
                  {"id":2,"webformatURL":"https://cdn.pixabay.com/2.jpg","tags":"mar, mar"},
                  {"id":3,"webformatURL":"https://cdn.pixabay.com/3.jpg","tags":"mar"},
                  {"id":4,"webformatURL":"https://cdn.pixabay.com/4.jpg","tags":"cafe, mar","imageWidth":800,"imageHeight":1000},
                  {"id":5,"webformatURL":"https://cdn.pixabay.com/5.jpg","tags":"MAR, CAFE","imageWidth":900,"imageHeight":1600},
                  {"id":5,"webformatURL":"https://cdn.pixabay.com/5.jpg","tags":"mar, cafe"},
                  {"id":6,"webformatURL":"https://example.invalid/6.jpg","tags":"mar, cafe"}
                ]}
                """);
        Path images = Files.createDirectory(temp.resolve("images"));
        for (int i = 1; i <= 6; i++) Files.writeString(images.resolve(i + ".jpg"), "photo-" + i);
        String query = " CAFÉ mar ";
        var choices = provider.alternatives(query, Set.of());
        assertEquals(List.of(5L, 4L, 2L, 3L), choices.stream().map(PixabayMediaProvider.Candidate::id).toList());
        Path target = temp.resolve("choice.jpg");
        assertThrows(IllegalArgumentException.class, () -> provider.saveChoice(query, 1, Set.of(), 1, target));
        provider.saveChoice(query, 5, Set.of(), 1, target);
        assertEquals("photo-5", Files.readString(target));

        var scene = new VideoScriptRequest.Scene("Teste", List.of(query), VideoScriptRequest.Effect.STATIC);
        var script = new VideoScriptRequest("Teste", "pt-BR", null, List.of(),
                VideoScriptRequest.MusicMood.CALM, List.of(scene, scene));
        var files = provider.downloadScenes(script, temp.resolve("output"));
        assertEquals("photo-5", Files.readString(files.getFirst()));
        assertEquals("photo-4", Files.readString(files.getLast()));
    }

    @Test
    void resolvesOnlySelectableImagesAndCreditsFromCache(@TempDir Path temp) throws Exception {
        var provider = new PixabayMediaProvider("offline-test", temp.toString(), new ObjectMapper());
        String key = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest("sea|vertical|photo|safesearch=true|10".getBytes(StandardCharsets.UTF_8)));
        Files.writeString(Files.createDirectory(temp.resolve("search")).resolve(key + ".json"), """
                {"hits":[
                  {"id":1,"webformatURL":"https://cdn.pixabay.com/one.jpg","user":"First"},
                  {"id":2,"webformatURL":"https://cdn.pixabay.com/two.jpg","user":"Second"},
                  {"id":3,"webformatURL":"https://example.invalid/photo.jpg","user":"Third"}
                ]}
                """);
        Path cached = Files.writeString(Files.createDirectory(temp.resolve("images")).resolve("2.jpg"), "test");
        Path dest = temp.resolve("out.jpg");
        var excluded = Set.of(1L);
        var choices = provider.alternatives(" SEA ", excluded);
        assertEquals(1, choices.size());
        assertEquals(2L, choices.getFirst().id());
        assertThrows(IllegalArgumentException.class, () -> provider.saveChoice("sea", 1, excluded, 7, dest));
        assertThrows(IllegalArgumentException.class, () -> provider.saveChoice("sea", 3, excluded, 7, dest));
        assertThrows(IllegalArgumentException.class, () -> provider.saveChoice("expired", 2, excluded, 7, dest));
        var credit = provider.saveChoice("sea", 2, excluded, 7, dest);
        assertEquals("Second", credit.author());
        assertEquals(7, credit.scene());
        assertEquals(-1, Files.mismatch(cached, dest));
    }
}

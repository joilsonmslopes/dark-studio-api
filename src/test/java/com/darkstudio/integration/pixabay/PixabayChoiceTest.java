package com.darkstudio.integration.pixabay;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PixabayChoiceTest {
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

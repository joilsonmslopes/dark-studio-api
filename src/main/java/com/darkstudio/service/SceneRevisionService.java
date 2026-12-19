package com.darkstudio.service;

import com.darkstudio.dto.VideoScriptRequest;
import com.darkstudio.integration.pixabay.PixabayMediaProvider;
import com.darkstudio.integration.pixabay.PixabayMediaProvider.MediaCredit;
import com.darkstudio.model.VideoJob;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

@Service
public class SceneRevisionService {
    private final VideoService videos;
    private final PixabayMediaProvider pixabay;
    private final ObjectMapper mapper;

    public SceneRevisionService(VideoService videos, PixabayMediaProvider pixabay, ObjectMapper mapper) {
        this.videos = videos;
        this.pixabay = pixabay;
        this.mapper = mapper;
    }

    public record SceneView(int number, String narration, List<String> keywords, String provider) {}

    private record Source(Path root, VideoScriptRequest script, List<MediaCredit> credits) {
        Set<Long> used() {
            Set<Long> ids = new HashSet<>();
            for (var credit : credits) if (credit.imageId() != null) ids.add(credit.imageId());
            return ids;
        }
    }

    private static ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Saved assets or credits unavailable");
    }

    private Source source(UUID id, int number) {
        Path root = videos.idleWorkspace(id);
        try {
            var script = mapper.readValue(root.resolve("script.json").toFile(), VideoScriptRequest.class);
            if (script == null || script.musicMood() == null || script.scenes() == null
                    || script.scenes().isEmpty() || script.scenes().size() > 10) throw conflict();
            int count = script.scenes().size();
            if (number < 1 || number > count) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            var saved = mapper.readValue(root.resolve("images/credits.json").toFile(), MediaCredit[].class);
            if (saved == null || saved.length != count || Arrays.asList(saved).contains(null)) throw conflict();
            var credits = new ArrayList<>(Arrays.asList(saved));
            credits.sort(Comparator.comparingInt(MediaCredit::scene));
            for (int i = 0; i < count; i++) {
                if (credits.get(i).scene() != i + 1 || script.scenes().get(i) == null) throw conflict();
            }
            return new Source(root, script, credits);
        } catch (IOException invalid) {
            throw conflict();
        }
    }

    public List<SceneView> scenes(UUID id) {
        var source = source(id, 1);
        List<SceneView> result = new ArrayList<>();
        for (int i = 0; i < source.credits.size(); i++) {
            var scene = source.script.scenes().get(i);
            result.add(new SceneView(i + 1, scene.narration(), scene.mediaKeywords(), source.credits.get(i).provider()));
        }
        return result;
    }

    private static Path image(Path root, int number) {
        return root.resolve("images").resolve(String.format(Locale.ROOT, "scene-%02d.jpg", number));
    }

    public Path image(UUID id, int number) {
        Path file = image(source(id, number).root, number);
        if (!Files.isRegularFile(file)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return file;
    }

    public List<PixabayMediaProvider.Candidate> search(UUID id, int number, String query) {
        var source = source(id, number);
        try {
            return pixabay.alternatives(query, source.used());
        } catch (IOException | IllegalStateException failure) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Image search unavailable");
        }
    }

    public VideoJob revise(UUID id, int number, MultipartFile file, String query, Long imageId, String author) {
        var source = source(id, number);
        boolean upload = file != null;
        if (upload ? imageId != null || query != null : imageId == null || query == null
                || query.isBlank() || query.length() > 100 || imageId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        if (author != null && (author.length() > 120 || author.chars().anyMatch(Character::isISOControl))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        UUID next = UUID.randomUUID();
        Path root = source.root.resolveSibling(next.toString());
        boolean created = false;
        boolean queued = false;
        try {
            Files.createDirectory(root);
            created = true;
            Files.createDirectory(root.resolve("images"));
            Path replacement = image(root, number);
            MediaCredit credit;
            if (upload) {
                saveUpload(file, replacement);
                credit = new MediaCredit(number, null, author == null ? "" : author.strip(),
                        null, "Local", "User supplied - verify usage rights");
            } else {
                try {
                    credit = pixabay.saveChoice(query, imageId, source.used(), number, replacement);
                } catch (IllegalArgumentException invalid) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired selection");
                } catch (IOException | IllegalStateException unavailable) {
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Image download unavailable");
                }
            }
            for (int i = 1; i <= source.credits.size(); i++) {
                if (i != number) Files.copy(image(source.root, i), image(root, i));
            }
            source.credits.set(number - 1, credit);
            mapper.writerWithDefaultPrettyPrinter().writeValue(root.resolve("images/credits.json").toFile(), source.credits);
            copyInputs(source, root);
            VideoJob job = videos.reprocess(next);
            queued = true;
            return job;
        } catch (IOException failure) {
            throw conflict();
        } finally {
            if (created && !queued) FileSystemUtils.deleteRecursively(root.toFile());
        }
    }

    private static void copyInputs(Source source, Path root) throws IOException {
        Files.copy(source.root.resolve("script.json"), root.resolve("script.json"));
        Files.createDirectory(root.resolve("audio"));
        for (String name : List.of("narration.mp3", "alignment.json", "normalized-alignment.json", "narration.txt")) {
            Path input = source.root.resolve("audio").resolve(name);
            if (Files.isRegularFile(input)) Files.copy(input, root.resolve("audio").resolve(name));
        }
        Files.createDirectory(root.resolve("music"));
        String category = source.script.musicMood().name().toLowerCase(Locale.ROOT);
        Path music = source.root.resolve("music").resolve(category);
        if (!Files.exists(music)) {
            Files.createFile(root.resolve("music/no-track"));
            return;
        }
        Path output = Files.createDirectory(root.resolve("music").resolve(category));
        for (String name : List.of("background.mp3", "credits.json")) {
            Files.copy(music.resolve(name), output.resolve(name));
        }
    }

    private static void saveUpload(MultipartFile file, Path target) throws IOException {
        if (file.getSize() > 8 * 1024 * 1024) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        var invalid = new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid JPEG or PNG");
        BufferedImage decoded;
        try (var bytes = file.getInputStream(); var input = ImageIO.createImageInputStream(bytes)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalid;
            var reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!"JPEG".equalsIgnoreCase(format) && !"PNG".equalsIgnoreCase(format)) throw invalid;
                reader.setInput(input);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 16_000_000) throw invalid;
                decoded = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException failure) {
            throw invalid;
        }
        var rgb = new BufferedImage(decoded.getWidth(), decoded.getHeight(), BufferedImage.TYPE_INT_RGB);
        var graphics = rgb.createGraphics();
        try {
            graphics.drawImage(decoded, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        if (!ImageIO.write(rgb, "jpg", target.toFile())) throw new IOException("JPEG encoding failed");
    }
}

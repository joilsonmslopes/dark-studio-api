
package com.darkstudio.integration.pixabay;

import com.darkstudio.dto.VideoScriptRequest;
import com.darkstudio.integration.media.MediaProvider;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import javax.imageio.ImageIO;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

@Service
@ConditionalOnProperty(
        name = "dark-studio.media.provider",
        havingValue = "pixabay"
)
public class PixabayMediaProvider implements MediaProvider {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(PixabayMediaProvider.class);

    private static final Duration CACHE_DURATION =
            Duration.ofHours(24);

    private static final int RESULTS_PER_PAGE = 10;

    private final String apiKey;

    private final RestClient apiClient;

    private final RestClient downloadClient;

    private final ObjectMapper objectMapper;

    private final Path cacheDirectory;

    public PixabayMediaProvider(

            @Value("${dark-studio.pixabay.api-key}")
            String apiKey,

            @Value("${dark-studio.pixabay.cache-dir}")
            String cacheDirectory,

            ObjectMapper objectMapper

    ) {

        if (apiKey == null || apiKey.isBlank()) {

            throw new IllegalStateException(
                    "PIXABAY_API_KEY is not configured"
            );
        }

        this.apiKey = apiKey;

        this.objectMapper = objectMapper;

        this.cacheDirectory = Path.of(cacheDirectory)
                .toAbsolutePath()
                .normalize();

        var requestFactory =
                new SimpleClientHttpRequestFactory();

        requestFactory.setConnectTimeout(10000);

        requestFactory.setReadTimeout(30000);

        this.apiClient = RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl("https://pixabay.com")
                .build();

        this.downloadClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public List<Path> downloadScenes(

            VideoScriptRequest script,

            Path directory

    ) throws IOException {

        Files.createDirectories(directory);

        List<Path> images = new ArrayList<>();

        List<MediaCredit> credits = new ArrayList<>();

        Set<Long> usedImageIds = new HashSet<>();

        for (int i = 0; i < script.scenes().size(); i++) {

            var scene = script.scenes().get(i);

            var image = findImage(
                    scene.mediaKeywords(),
                    usedImageIds
            );

            String fileName = String.format(
                    Locale.ROOT,
                    "scene-%02d.jpg",
                    i + 1
            );

            Path destination = directory.resolve(
                    fileName
            );

            downloadImage(
                    image,
                    destination
            );

            usedImageIds.add(image.id());

            images.add(destination);

            credits.add(credit(i + 1, image));

            LOGGER.info(
                    "Scene {} downloaded",
                    i + 1
            );
        }

        objectMapper.writerWithDefaultPrettyPrinter()
                .writeValue(
                        directory.resolve("credits.json").toFile(),
                        credits
                );

        return List.copyOf(images);
    }

    private PixabayResponse.Image findImage(

            List<String> keywords,

            Set<Long> usedImageIds

    ) throws IOException {

        for (String orientation : List.of("vertical", "all")) {

            for (String keyword : keywords) {

                PixabayResponse response = search(
                        keyword,
                        orientation
                );

                var image = ranked(keyword, response, usedImageIds)
                        .findFirst();

                if (image.isPresent()) {

                    return image.get();
                }
            }
        }

        throw new IllegalStateException(
                "No suitable Pixabay image found for: "
                        + keywords
        );
    }

    private static MediaCredit credit(int scene, PixabayResponse.Image image) {
        return new MediaCredit(scene, image.id(), image.user(), image.pageUrl(),
                "Pixabay", "Pixabay Content License");
    }

    public record Candidate(long id, String preview, String author) {}

    public List<Candidate> alternatives(String query, Set<Long> excluded) throws IOException {
        return choices(query, search(query, "vertical"), excluded).stream()
                .map(image -> new Candidate(image.id(), image.webformatUrl(), image.user())).toList();
    }

    private Stream<PixabayResponse.Image> ranked(
            String query, PixabayResponse response, Set<Long> excluded) {
        if (response.hits() == null) return Stream.empty();
        return response.hits().stream()
                .filter(image -> image != null && image.id() != null && !excluded.contains(image.id()))
                .filter(image -> allowed(getImageUrl(image)))
                .sorted(PixabayRanking.forQuery(query));
    }

    private List<PixabayResponse.Image> choices(String query, PixabayResponse response, Set<Long> excluded) {
        Set<Long> seen = new HashSet<>();
        return ranked(query, response, excluded)
                .filter(image -> allowed(image.webformatUrl()))
                .filter(image -> seen.add(image.id()))
                .limit(4).toList();
    }

    public MediaCredit saveChoice(String query, long id, Set<Long> excluded, int scene, Path file)
            throws IOException {
        // Never accept a client-provided download URL or attribution.
        Path cached = searchFile(query, "vertical");
        if (!isCacheValid(cached)) throw new IllegalArgumentException("Search expired");
        var response = objectMapper.readValue(cached.toFile(), PixabayResponse.class);
        var image = choices(query, response, excluded).stream().filter(item -> item.id() == id)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Invalid selection"));
        downloadImage(image, file);
        return credit(scene, image);
    }

    private Path searchFile(String keyword, String orientation) {
        String key = generateCacheKey(keyword.strip().toLowerCase(Locale.ROOT) + "|" + orientation
                + "|photo|safesearch=true|" + RESULTS_PER_PAGE);
        return cacheDirectory.resolve("search").resolve(key + ".json");
    }

    private synchronized PixabayResponse search(

            String keyword,

            String orientation

    ) throws IOException {

        String normalizedKeyword = keyword
                .strip()
                .toLowerCase(Locale.ROOT);

        Path cacheFile = searchFile(normalizedKeyword, orientation);
        Files.createDirectories(cacheFile.getParent());

        if (isCacheValid(cacheFile)) {

            LOGGER.info(
                    "Pixabay cache hit ({})",
                    orientation
            );

            return objectMapper.readValue(
                    cacheFile.toFile(),
                    PixabayResponse.class
            );
        }

        LOGGER.info(
                "Searching Pixabay ({})",
                orientation
        );

        PixabayResponse response;

        try {

            response = apiClient.get()
                    .uri(builder -> builder
                            .path("/api/")
                            .queryParam("key", "{key}")
                            .queryParam("q", "{keyword}")
                            .queryParam("image_type", "photo")
                            .queryParam("orientation", orientation)
                            .queryParam("per_page", RESULTS_PER_PAGE)
                            .queryParam("safesearch", true)
                            .build(apiKey, normalizedKeyword)
                    )
                    .retrieve()
                    .body(PixabayResponse.class);

        } catch (RestClientResponseException exception) {

            if (exception.getStatusCode().value() == 429) {

                throw new IllegalStateException(
                        "Pixabay API rate limit exceeded"
                );
            }

            throw new IllegalStateException(
                    "Pixabay API returned HTTP "
                            + exception.getStatusCode().value()
            );

        } catch (RestClientException exception) {

            throw new IllegalStateException(
                    "Could not communicate with Pixabay API"
            );
        }

        if (response == null) {

            throw new IllegalStateException(
                    "Pixabay returned an empty response"
            );
        }

        objectMapper.writeValue(
                cacheFile.toFile(),
                response
        );

        return response;
    }

    private boolean isCacheValid(
            Path cacheFile
    ) throws IOException {

        if (!Files.isRegularFile(cacheFile)) {

            return false;
        }

        Instant lastModified = Files
                .getLastModifiedTime(cacheFile)
                .toInstant();

        return lastModified
                .plus(CACHE_DURATION)
                .isAfter(Instant.now());
    }

    private String generateCacheKey(
            String value
    ) {

        try {

            byte[] hash = MessageDigest
                    .getInstance("SHA-256")
                    .digest(
                            value.getBytes(
                                    StandardCharsets.UTF_8
                            )
                    );

            return HexFormat.of()
                    .formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "SHA-256 algorithm unavailable",
                    exception
            );
        }
    }

    private String getImageUrl(
            PixabayResponse.Image image
    ) {

        if (image.fullHdUrl() != null
                && !image.fullHdUrl().isBlank()) {

            return image.fullHdUrl();
        }

        if (image.largeImageUrl() != null
                && !image.largeImageUrl().isBlank()) {

            return image.largeImageUrl();
        }

        if (image.webformatUrl() != null
                && !image.webformatUrl().isBlank()) {

            return image.webformatUrl();
        }

        return null;
    }

    private static boolean allowed(String url) {
        if (url == null) return false;
        try {
            URI uri = URI.create(url);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getUserInfo() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443)
                    && ("pixabay.com".equalsIgnoreCase(uri.getHost())
                    || "cdn.pixabay.com".equalsIgnoreCase(uri.getHost()));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private void downloadImage(

            PixabayResponse.Image image,

            Path destination

    ) throws IOException {

        Path imageCache = cacheDirectory.resolve(
                "images"
        );

        Files.createDirectories(imageCache);

        Path cachedImage = imageCache.resolve(
                image.id() + ".jpg"
        );

        if (Files.isRegularFile(cachedImage)) {

            Files.copy(
                    cachedImage,
                    destination,
                    StandardCopyOption.REPLACE_EXISTING
            );

            LOGGER.info("Reusing cached Pixabay image");

            return;
        }

        if (!allowed(getImageUrl(image))) {
            throw new IllegalStateException(
                    "Unexpected Pixabay image source"
            );
        }
        URI uri = URI.create(getImageUrl(image));

        byte[] content;

        try {

            content = downloadClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(byte[].class);

        } catch (RestClientException exception) {

            throw new IllegalStateException(
                    "Failed to download Pixabay image: "
                            + image.id()
            );
        }

        if (content == null || content.length == 0) {

            throw new IllegalStateException(
                    "Downloaded image is empty: "
                            + image.id()
            );
        }

        BufferedImage decoded = ImageIO.read(
                new ByteArrayInputStream(content)
        );

        if (decoded == null) {

            throw new IllegalStateException(
                    "Downloaded content is not a valid image"
            );
        }

        BufferedImage rgbImage = new BufferedImage(
                decoded.getWidth(),
                decoded.getHeight(),
                BufferedImage.TYPE_INT_RGB
        );

        Graphics2D graphics = rgbImage.createGraphics();

        try {

            graphics.drawImage(
                    decoded,
                    0,
                    0,
                    null
            );

        } finally {

            graphics.dispose();
        }

        Path temporary = Files.createTempFile(
                imageCache,
                ".download-",
                ".jpg"
        );

        try {

            boolean saved = ImageIO.write(
                    rgbImage,
                    "jpg",
                    temporary.toFile()
            );

            if (!saved) {

                throw new IOException(
                        "Could not save Pixabay image"
                );
            }

            Files.move(
                    temporary,
                    cachedImage,
                    StandardCopyOption.REPLACE_EXISTING
            );

        } finally {

            Files.deleteIfExists(temporary);
        }

        Files.copy(
                cachedImage,
                destination,
                StandardCopyOption.REPLACE_EXISTING
        );
    }

    public record MediaCredit(

            int scene,

            Long imageId,

            String author,

            String sourceUrl,

            String provider,

            String license

    ) {
    }
}

package com.darkstudio.integration.pixabay;

import com.darkstudio.integration.pixabay.PixabayResponse.Image;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class PixabayRanking {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");

    private PixabayRanking() {}

    static Comparator<Image> forQuery(String query) {
        Set<String> terms = words(query);
        return Comparator.<Image>comparingLong(image -> words(image.tags()).stream()
                        .filter(terms::contains).count())
                .reversed()
                .thenComparingDouble(PixabayRanking::cropLoss);
    }

    private static Set<String> words(String text) {
        if (text == null || text.isBlank()) return Set.of();
        String normalized = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        String plain = MARKS.matcher(normalized).replaceAll("");
        Set<String> words = new HashSet<>(List.of(SEPARATORS.split(plain)));
        words.remove("");
        return words;
    }

    // Fraction of the source area discarded when filling a 9:16 frame.
    private static double cropLoss(Image image) {
        if (image.imageWidth() <= 0 || image.imageHeight() <= 0) return 1;
        double width = image.imageWidth() * 16.0;
        double height = image.imageHeight() * 9.0;
        return 1 - Math.min(width, height) / Math.max(width, height);
    }
}

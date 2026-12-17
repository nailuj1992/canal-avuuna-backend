package co.com.canalavuuna.usecase.sync;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Textos sinteticos deterministas: cada semilla da un texto distinto, con vocabulario compartido. */
final class Texts {

    private static final String[] SYLLABLES = {"ma", "re", "ti", "lo", "su", "ca", "ne", "dri", "ul", "an", "per",
        "so", "vel", "mi", "ta", "go", "ri", "es", "ba", "cor"};
    private static final List<String> VOCABULARY = new ArrayList<>();

    static {
        Random random = new Random(7);
        while (VOCABULARY.size() < 1500) {
            int n = 2 + random.nextInt(3);
            StringBuilder word = new StringBuilder();
            for (int i = 0; i < n; i++) {
                word.append(SYLLABLES[random.nextInt(SYLLABLES.length)]);
            }
            if (!VOCABULARY.contains(word.toString())) {
                VOCABULARY.add(word.toString());
            }
        }
    }

    private Texts() {
    }

    static String words(long seed, int count) {
        Random random = new Random(seed);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(i % 12 == 0 ? ". " : " ");
            }
            sb.append(VOCABULARY.get(random.nextInt(VOCABULARY.size())));
        }
        return sb.append('.').toString();
    }

    /** Cambia una palabra de cada {@code every} (una edicion menor si {@code every} es grande). */
    static String edit(String text, int every, long seed) {
        Random random = new Random(seed);
        String[] parts = text.split(" ");
        for (int i = 0; i < parts.length; i += every) {
            parts[i] = VOCABULARY.get(random.nextInt(VOCABULARY.size()));
        }
        return String.join(" ", parts);
    }

    static String firstHalf(String text) {
        String[] parts = text.split(" ");
        return String.join(" ", Arrays.copyOfRange(parts, 0, parts.length / 2));
    }

    static String secondHalf(String text) {
        String[] parts = text.split(" ");
        return String.join(" ", Arrays.copyOfRange(parts, parts.length / 2, parts.length));
    }
}

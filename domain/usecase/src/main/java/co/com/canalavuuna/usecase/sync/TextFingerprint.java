package co.com.canalavuuna.usecase.sync;

import java.util.Arrays;
import java.util.List;

/**
 * Huella de un texto para compararlo con otros: los grupos de palabras seguidas ("shingles") que contiene, como
 * numeros ordenados, y una firma MinHash corta para descartar rapido los pares que no se parecen.
 *
 * <p>El parecido (Jaccard) es la fraccion de grupos en comun; la contencion de A en B es la fraccion de los grupos de A
 * que estan en B (sirve para sospechar que un capitulo se dividio o que dos se fusionaron).
 */
public final class TextFingerprint {

    private static final int SIGNATURE_SIZE = 64;
    private static final int LONG_SHINGLE = 5;
    private static final int SHORT_SHINGLE = 3;
    private static final int SHORT_TEXT = 60;
    private static final long[] SEEDS = new long[SIGNATURE_SIZE];

    static {
        long seed = 0x9E3779B97F4A7C15L;
        for (int i = 0; i < SIGNATURE_SIZE; i++) {
            seed = mix(seed + i);
            SEEDS[i] = seed;
        }
    }

    private final long[] shingles;
    private final long[] signature;
    private final int wordCount;

    private TextFingerprint(long[] shingles, long[] signature, int wordCount) {
        this.shingles = shingles;
        this.signature = signature;
        this.wordCount = wordCount;
    }

    public static TextFingerprint of(String text) {
        List<String> words = SyncText.words(text);
        int k = words.size() < SHORT_TEXT ? SHORT_SHINGLE : LONG_SHINGLE;
        long[] values;
        if (words.isEmpty()) {
            values = new long[0];
        } else if (words.size() < k) {
            values = new long[] {hash(String.join(" ", words))};
        } else {
            values = new long[words.size() - k + 1];
            for (int i = 0; i < values.length; i++) {
                long h = 0x84222325CBF29CE4L;
                for (int j = i; j < i + k; j++) {
                    h = mix(h ^ hash(words.get(j)));
                }
                values[i] = h;
            }
        }
        long[] sorted = Arrays.stream(values).sorted().distinct().toArray();
        long[] signature = new long[SIGNATURE_SIZE];
        Arrays.fill(signature, Long.MAX_VALUE);
        for (long value : sorted) {
            for (int i = 0; i < SIGNATURE_SIZE; i++) {
                long h = mix(value ^ SEEDS[i]);
                if (h < signature[i]) {
                    signature[i] = h;
                }
            }
        }
        return new TextFingerprint(sorted, signature, words.size());
    }

    public int wordCount() {
        return wordCount;
    }

    public boolean isEmpty() {
        return shingles.length == 0;
    }

    /** Estimacion rapida del parecido (0..1). */
    public double estimate(TextFingerprint other) {
        if (isEmpty() || other.isEmpty()) {
            return 0;
        }
        int same = 0;
        for (int i = 0; i < SIGNATURE_SIZE; i++) {
            if (signature[i] == other.signature[i]) {
                same++;
            }
        }
        return (double) same / SIGNATURE_SIZE;
    }

    /** Parecido exacto (Jaccard) de los grupos de palabras (0..1). */
    public double similarity(TextFingerprint other) {
        if (isEmpty() || other.isEmpty()) {
            return 0;
        }
        int common = common(other);
        return (double) common / (shingles.length + other.shingles.length - common);
    }

    /** Fraccion de este texto que tambien esta en {@code other} (0..1). */
    public double containedIn(TextFingerprint other) {
        if (isEmpty() || other.isEmpty()) {
            return 0;
        }
        return (double) common(other) / shingles.length;
    }

    private int common(TextFingerprint other) {
        int i = 0;
        int j = 0;
        int common = 0;
        long[] a = shingles;
        long[] b = other.shingles;
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                common++;
                i++;
                j++;
            } else if (a[i] < b[j]) {
                i++;
            } else {
                j++;
            }
        }
        return common;
    }

    private static long hash(String text) {
        long h = 0xCBF29CE484222325L;
        for (int i = 0; i < text.length(); i++) {
            h ^= text.charAt(i);
            h *= 0x100000001B3L;
        }
        return mix(h);
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}

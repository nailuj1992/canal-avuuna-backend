package co.com.canalavuuna.usecase.sync;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Normalizacion de texto, numeros escritos de varias formas y slugs. */
public final class SyncText {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern ROMAN = Pattern.compile("(?i)M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})");
    private static final Pattern DIGITS = Pattern.compile("\\d{1,4}");
    private static final Pattern CHAPTER_PREFIX = Pattern.compile(
            "^(capitulo|chapter|cap|libro|book|prologo|prologue|epilogo|epilogue)\\s+(\\S+)\\s*");
    private static final Map<String, Integer> WORDS = Map.ofEntries(
            Map.entry("uno", 1), Map.entry("una", 1), Map.entry("primero", 1), Map.entry("primera", 1),
            Map.entry("dos", 2), Map.entry("segundo", 2), Map.entry("segunda", 2),
            Map.entry("tres", 3), Map.entry("tercero", 3), Map.entry("tercera", 3),
            Map.entry("cuatro", 4), Map.entry("cuarto", 4), Map.entry("cuarta", 4),
            Map.entry("cinco", 5), Map.entry("quinto", 5), Map.entry("quinta", 5),
            Map.entry("seis", 6), Map.entry("sexto", 6), Map.entry("sexta", 6),
            Map.entry("siete", 7), Map.entry("septimo", 7), Map.entry("septima", 7),
            Map.entry("ocho", 8), Map.entry("octavo", 8), Map.entry("octava", 8),
            Map.entry("nueve", 9), Map.entry("noveno", 9), Map.entry("novena", 9),
            Map.entry("diez", 10), Map.entry("decimo", 10), Map.entry("decima", 10),
            Map.entry("once", 11), Map.entry("undecimo", 11), Map.entry("undecima", 11),
            Map.entry("doce", 12), Map.entry("duodecimo", 12), Map.entry("duodecima", 12),
            Map.entry("trece", 13), Map.entry("catorce", 14), Map.entry("quince", 15), Map.entry("dieciseis", 16),
            Map.entry("diecisiete", 17), Map.entry("dieciocho", 18), Map.entry("diecinueve", 19),
            Map.entry("veinte", 20), Map.entry("veintiuno", 21), Map.entry("veintiuna", 21),
            Map.entry("veintidos", 22), Map.entry("veintitres", 23), Map.entry("veinticuatro", 24),
            Map.entry("veinticinco", 25), Map.entry("veintiseis", 26), Map.entry("veintisiete", 27),
            Map.entry("veintiocho", 28), Map.entry("veintinueve", 29), Map.entry("treinta", 30),
            Map.entry("cuarenta", 40), Map.entry("cincuenta", 50), Map.entry("sesenta", 60),
            Map.entry("setenta", 70), Map.entry("ochenta", 80), Map.entry("noventa", 90),
            Map.entry("one", 1), Map.entry("two", 2), Map.entry("three", 3), Map.entry("four", 4),
            Map.entry("five", 5), Map.entry("six", 6), Map.entry("seven", 7), Map.entry("eight", 8),
            Map.entry("nine", 9), Map.entry("ten", 10), Map.entry("eleven", 11), Map.entry("twelve", 12));
    private static final Set<Integer> TENS = Set.of(30, 40, 50, 60, 70, 80, 90);

    private SyncText() {
    }

    /** Minusculas, sin acentos ni puntuacion, espacios simples ("¡La Caída!" -> "la caida"). */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String plain = DIACRITICS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
        return NON_WORD.matcher(plain.toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
    }

    /** Palabras normalizadas. */
    public static List<String> words(String text) {
        String normalized = normalize(text);
        return normalized.isEmpty() ? List.of() : Arrays.asList(normalized.split(" "));
    }

    /**
     * Numero escrito en cifras ("12"), romanos ("XII") o letras ("doce", "veintiuno", "treinta y dos", "primero").
     * Null si no es un numero.
     */
    public static Integer parseNumber(String raw) {
        String text = normalize(raw);
        if (text.isEmpty()) {
            return null;
        }
        if (DIGITS.matcher(text).matches()) {
            int value = Integer.parseInt(text);
            return value > 0 ? value : null;
        }
        if (!text.contains(" ") && ROMAN.matcher(text).matches()) {
            return roman(text.toUpperCase(Locale.ROOT));
        }
        Integer word = WORDS.get(text);
        if (word != null) {
            return word;
        }
        String[] parts = text.split(" ");
        if (parts.length == 3 && "y".equals(parts[1])) {
            Integer tens = WORDS.get(parts[0]);
            Integer units = WORDS.get(parts[2]);
            if (tens != null && units != null && TENS.contains(tens) && units < 10) {
                return tens + units;
            }
        }
        return null;
    }

    private static Integer roman(String text) {
        if (text.isEmpty()) {
            return null;
        }
        int total = 0;
        int previous = 0;
        for (int i = text.length() - 1; i >= 0; i--) {
            int value = switch (text.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                case 'L' -> 50;
                case 'C' -> 100;
                case 'D' -> 500;
                default -> 1000;
            };
            total += value < previous ? -value : value;
            previous = Math.max(previous, value);
        }
        return total > 0 ? total : null;
    }

    /**
     * Titulo normalizado para comparar: sin el prefijo "Capitulo 3", "Libro II"... ("Capítulo 3 — La Caída" ->
     * "la caida").
     */
    public static String comparableTitle(String title) {
        String normalized = normalize(title);
        java.util.regex.Matcher m = CHAPTER_PREFIX.matcher(normalized);
        if (m.find() && parseNumber(m.group(2)) != null) {
            normalized = normalized.substring(m.end()).strip();
        }
        return normalized;
    }

    /** Parecido de dos titulos (0..1): 1 si son iguales una vez normalizados; si no, palabras en comun. */
    public static double titleSimilarity(String a, String b) {
        String x = comparableTitle(a);
        String y = comparableTitle(b);
        if (x.isEmpty() || y.isEmpty()) {
            return 0;
        }
        if (x.equals(y)) {
            return 1;
        }
        Set<String> wa = new HashSet<>(Arrays.asList(x.split(" ")));
        Set<String> wb = new HashSet<>(Arrays.asList(y.split(" ")));
        Set<String> union = new HashSet<>(wa);
        union.addAll(wb);
        wa.retainAll(wb);
        return union.isEmpty() ? 0 : (double) wa.size() / union.size();
    }

    /** Slug para una URL: "La Caída del Reino" -> "la-caida-del-reino" (como mucho {@code max} caracteres). */
    public static String slugify(String text, int max) {
        String slug = normalize(text).replace(' ', '-');
        if (slug.length() > max) {
            slug = slug.substring(0, max);
            int cut = slug.lastIndexOf('-');
            if (cut > max / 2) {
                slug = slug.substring(0, cut);
            }
        }
        slug = trimDashes(slug);
        return slug.isEmpty() ? "capitulo" : slug;
    }

    /** Sin guiones al principio ni al final. */
    static String trimDashes(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == '-') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == '-') {
            end--;
        }
        return value.substring(start, end);
    }

    /** {@code base}, o {@code base-2}, {@code base-3}... el primero que no este en {@code taken}. */
    public static String uniqueSlug(String base, Set<String> taken, int max) {
        if (!taken.contains(base)) {
            return base;
        }
        for (int i = 2; ; i++) {
            String suffix = "-" + i;
            String head = base.length() + suffix.length() > max ? base.substring(0, max - suffix.length()) : base;
            String candidate = trimDashes(head) + suffix;
            if (!taken.contains(candidate)) {
                return candidate;
            }
        }
    }

    /** Cantidad de palabras (misma idea que el contador del editor: letras o numeros seguidos). */
    public static int countWords(String text) {
        return words(text).size();
    }
}

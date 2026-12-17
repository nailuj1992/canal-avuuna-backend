package co.com.canalavuuna.usecase.sync;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SyncTextTest {

    @Test
    void parsesChapterAndBookNumbers() {
        assertThat(SyncText.parseNumber("12")).isEqualTo(12);
        assertThat(SyncText.parseNumber("XIV")).isEqualTo(14);
        assertThat(SyncText.parseNumber("iv")).isEqualTo(4);
        assertThat(SyncText.parseNumber("uno")).isEqualTo(1);
        assertThat(SyncText.parseNumber("Treinta y dos")).isEqualTo(32);
        assertThat(SyncText.parseNumber("primero")).isEqualTo(1);
        assertThat(SyncText.parseNumber("seven")).isEqualTo(7);
        assertThat(SyncText.parseNumber("la llegada")).isNull();
    }

    @Test
    void slugsAreUniqueAndBounded() {
        assertThat(SyncText.slugify("¡El Río de Ceniza!", 80)).isEqualTo("el-rio-de-ceniza");
        assertThat(SyncText.uniqueSlug("uno", Set.of("uno", "uno-2"), 80)).isEqualTo("uno-3");
        assertThat(SyncText.slugify("a".repeat(100), 80)).hasSizeLessThanOrEqualTo(80);
        assertThat(SyncText.uniqueSlug("a".repeat(80), Set.of("a".repeat(80)), 80)).hasSize(80).endsWith("-2");
        assertThat(SyncText.slugify("¿?", 80)).isEqualTo("capitulo");
    }

    @Test
    void titleSimilarityIgnoresAccentsCaseAndNumbering() {
        assertThat(SyncText.titleSimilarity("El Río", "el rio")).isEqualTo(1.0);
        assertThat(SyncText.titleSimilarity("La llegada", "Una partida")).isLessThan(0.5);
    }

    @Test
    void fingerprintsMeasureSharedText() {
        String a = Texts.words(1, 500);
        TextFingerprint whole = TextFingerprint.of(a);
        TextFingerprint half = TextFingerprint.of(Texts.firstHalf(a));
        TextFingerprint other = TextFingerprint.of(Texts.words(2, 500));

        assertThat(whole.similarity(TextFingerprint.of(a))).isEqualTo(1.0);
        assertThat(half.containedIn(whole)).isGreaterThan(0.95);
        assertThat(whole.similarity(half)).isBetween(0.4, 0.6);
        assertThat(whole.similarity(other)).isLessThan(0.05);
        assertThat(whole.estimate(other)).isLessThan(0.1);
        assertThat(TextFingerprint.of("").isEmpty()).isTrue();
    }
}

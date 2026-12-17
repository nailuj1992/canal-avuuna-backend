package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.usecase.sync.StructureDetector.Kind;
import co.com.canalavuuna.usecase.sync.StructureDetector.Parsed;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class HeadingParsingTest {

    @Test
    void readsChapterAndBookHeadings() {
        assertThat(StructureDetector.parseHeading("Capítulo 3 — La caída"))
                .isEqualTo(new Parsed(Kind.CHAPTER, 3, "La caída"));
        assertThat(StructureDetector.parseHeading("CAPÍTULO IV - El retiro"))
                .isEqualTo(new Parsed(Kind.CHAPTER, 4, "El retiro"));
        assertThat(StructureDetector.parseHeading("Chapter 12: The end"))
                .isEqualTo(new Parsed(Kind.CHAPTER, 12, "The end"));
        assertThat(StructureDetector.parseHeading("Cap. 5")).isEqualTo(new Parsed(Kind.CHAPTER, 5, null));
        assertThat(StructureDetector.parseHeading("Capítulo treinta y dos"))
                .isEqualTo(new Parsed(Kind.CHAPTER, 32, null));
        assertThat(StructureDetector.parseHeading("LIBRO II — EL VIAJE AL SUR"))
                .isEqualTo(new Parsed(Kind.BOOK, 2, "EL VIAJE AL SUR"));
        assertThat(StructureDetector.parseHeading("Book 1 | Beginnings"))
                .isEqualTo(new Parsed(Kind.BOOK, 1, "Beginnings"));
        // Un guion pegado no separa: es parte del titulo.
        assertThat(StructureDetector.parseHeading("Capítulo 2 Medio-día"))
                .isEqualTo(new Parsed(Kind.CHAPTER, 2, "Medio-día"));
    }

    @Test
    void readsPrologueAndEpilogue() {
        assertThat(StructureDetector.parseHeading("PRÓLOGO")).isEqualTo(new Parsed(Kind.PROLOGUE, null, null));
        assertThat(StructureDetector.parseHeading("Prólogo - Un viejo juramento"))
                .isEqualTo(new Parsed(Kind.PROLOGUE, null, "Un viejo juramento"));
        assertThat(StructureDetector.parseHeading("Epílogo: Después"))
                .isEqualTo(new Parsed(Kind.EPILOGUE, null, "Después"));
        assertThat(StructureDetector.parseHeading("Epilogue")).isEqualTo(new Parsed(Kind.EPILOGUE, null, null));
    }

    @Test
    void ignoresWhatIsNotAHeading() {
        assertThat(StructureDetector.parseHeading("Capítulos más tarde llegó la noche")).isNull();
        assertThat(StructureDetector.parseHeading("Librería del puerto")).isNull();
        assertThat(StructureDetector.parseHeading("Prologando la espera")).isNull();
        assertThat(StructureDetector.parseHeading("Capítulo-3")).isNull();
        assertThat(StructureDetector.parseHeading("Capítulo")).isNull();
        assertThat(StructureDetector.parseHeading("Libro abierto sobre la mesa")).isNull();
    }

    @Test
    void findsTheFirstSeparatorWithItsSpaces() {
        assertThat(StructureDetector.findSeparator("3 — La caída")).containsExactly(1, 4);
        assertThat(StructureDetector.findSeparator("3: La caída")).containsExactly(1, 3);
        assertThat(StructureDetector.findSeparator("3 - La caída")).containsExactly(1, 4);
        assertThat(StructureDetector.findSeparator("Medio-día")).isEmpty();
        assertThat(StructureDetector.findSeparator("sin separador")).isEmpty();
    }

    @Test
    void recognizesTableOfContentsLines() {
        assertThat(StructureDetector.looksLikeTocLine("Capítulo 1 — El comienzo ........ 12")).isTrue();
        assertThat(StructureDetector.looksLikeTocLine("Capítulo 1……45")).isTrue();
        assertThat(StructureDetector.looksLikeTocLine("Capítulo 1\t7")).isTrue();
        assertThat(StructureDetector.looksLikeTocLine("Capítulo 1    103 ")).isTrue();
        assertThat(StructureDetector.looksLikeTocLine("Capítulo 1 — El comienzo")).isFalse();
        assertThat(StructureDetector.looksLikeTocLine("Tenía 12")).isFalse();
        assertThat(StructureDetector.looksLikeTocLine("El año ... 12345")).isFalse();
        assertThat(StructureDetector.looksLikeTocLine("Eran las 12.. 30")).isFalse();
    }

    @Test
    void longInputsStayFast() {
        String spaces = " ".repeat(200_000) + "z";
        String dots = "Capítulo 1 " + ".".repeat(200_000) + "a";
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            assertThat(StructureDetector.parseHeading("Capítulo" + spaces)).isNull();
            assertThat(StructureDetector.parseHeading("Prólogo" + spaces)).isNotNull();
            assertThat(StructureDetector.looksLikeTocLine(dots)).isFalse();
            assertThat(StructureDetector.looksLikeTocLine(spaces)).isFalse();
        });
    }
}

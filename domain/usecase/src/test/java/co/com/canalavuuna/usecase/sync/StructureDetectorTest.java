package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.sync.BlockType;
import co.com.canalavuuna.model.sync.DetectedChapter;
import co.com.canalavuuna.model.sync.DetectedOutline;
import co.com.canalavuuna.model.sync.DetectedSection;
import co.com.canalavuuna.model.sync.DetectionSettings;
import co.com.canalavuuna.model.sync.ManuscriptBlock;
import co.com.canalavuuna.model.sync.ManuscriptRun;
import co.com.canalavuuna.model.sync.NoticeLevel;
import co.com.canalavuuna.model.sync.SectionKind;
import co.com.canalavuuna.model.sync.StructureOverride;
import co.com.canalavuuna.model.sync.StructureRole;
import co.com.canalavuuna.model.sync.SyncNotice;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StructureDetectorTest {

    private final StructureDetector detector = new StructureDetector(DetectionSettings.DEFAULTS);
    private final List<ManuscriptBlock> blocks = new ArrayList<>();
    private final Map<String, List<ManuscriptBlock>> texts = new HashMap<>();
    private long seed;

    // ------------------------------------------------------------------------------------------------- ayudas

    private void heading(String text, String style, boolean pageBreak) {
        blocks.add(new ManuscriptBlock(blocks.size(), BlockType.PARAGRAPH, List.of(ManuscriptRun.plain(text)), null,
                style, style == null ? null : 0, "center", style == null ? 1.0 : 1.6, pageBreak, false, null, null,
                null, null, null, List.of()));
    }

    private void body(int paragraphs) {
        for (int i = 0; i < paragraphs; i++) {
            blocks.add(ManuscriptBlock.paragraph(blocks.size(), Texts.words(++seed, 80)));
        }
    }

    private void chapter(String heading, int paragraphs) {
        heading(heading, "Heading 2", true);
        body(paragraphs);
    }

    private DetectedOutline detect(List<StructureOverride> overrides) {
        texts.clear();
        return detector.detect(consumer -> blocks.forEach(consumer), overrides, 3000,
                (section, chapter, content) -> texts.put(chapter.key(), content));
    }

    private static List<String> titles(DetectedSection section) {
        return section.chapters().stream().map(DetectedChapter::title).toList();
    }

    private static boolean has(List<SyncNotice> notices, String code) {
        return notices.stream().anyMatch(n -> n.code().equals(code));
    }

    // ------------------------------------------------------------------------------------------------- pruebas

    @Test
    void detectsPrologueBooksChaptersAndEpilogue() {
        heading("Prólogo", "Heading 1", true);
        body(3);
        heading("Libro I — El despertar", "Heading 1", true);
        chapter("Capítulo 1 — La llegada", 4);
        chapter("Capítulo 2: El río", 4);
        heading("Libro II — La caída", "Heading 1", true);
        chapter("Capítulo 1 - Ceniza", 4);
        heading("Epílogo", "Heading 1", true);
        body(2);

        DetectedOutline outline = detect(List.of());

        assertThat(outline.sections()).extracting(DetectedSection::kind)
                .containsExactly(SectionKind.PROLOGUE, SectionKind.BOOK, SectionKind.BOOK, SectionKind.EPILOGUE);
        DetectedSection first = outline.sections().get(1);
        assertThat(first.number()).isEqualTo(1);
        assertThat(first.title()).isEqualTo("El despertar");
        assertThat(titles(first)).containsExactly("La llegada", "El río");
        assertThat(first.chapters()).extracting(DetectedChapter::declaredNumber).containsExactly(1, 2);
        assertThat(outline.sections().get(2).number()).isEqualTo(2);
        assertThat(titles(outline.sections().get(2))).containsExactly("Ceniza");
        // Prologo y epilogo sin capitulos: su texto es un capitulo implicito.
        assertThat(outline.sections().getFirst().chapters()).hasSize(1);
        assertThat(outline.sections().getLast().chapters()).hasSize(1);
        assertThat(outline.chapterCount()).isEqualTo(5);
        assertThat(outline.notices()).noneMatch(n -> n.level() == NoticeLevel.ERROR);
        // Cada capitulo recibe su texto sin el encabezado.
        String llegada = first.chapters().getFirst().key();
        assertThat(texts.get(llegada)).hasSize(4).noneMatch(b -> b.text().startsWith("Capítulo"));
    }

    @Test
    void worksWithoutStylesUsingTheTextPatterns() {
        heading("LIBRO PRIMERO", null, false);
        heading("Capítulo uno", null, false);
        body(5);
        heading("Capítulo dos", null, false);
        body(5);
        heading("Capítulo tres", null, false);
        body(5);

        DetectedOutline outline = detect(List.of());

        assertThat(outline.sections()).hasSize(1);
        assertThat(outline.sections().getFirst().chapters()).extracting(DetectedChapter::declaredNumber)
                .containsExactly(1, 2, 3);
    }

    @Test
    void skipsTheTableOfContents() {
        heading("Índice", "Heading 1", true);
        heading("Capítulo 1 — La llegada ........ 3", "TOC 1", false);
        heading("Capítulo 2 — El río ........ 9", "TOC 1", false);
        heading("Capítulo 3 — Ceniza ........ 15", "TOC 1", false);
        chapter("Capítulo 1 — La llegada", 4);
        chapter("Capítulo 2 — El río", 4);
        chapter("Capítulo 3 — Ceniza", 4);

        DetectedOutline outline = detect(List.of());

        assertThat(outline.chapterCount()).isEqualTo(3);
        assertThat(outline.sections().getFirst().chapters()).allMatch(c -> c.toSeq() - c.fromSeq() == 3);
        assertThat(outline.notices()).anyMatch(n -> n.code().equals("TABLE_OF_CONTENTS_SKIPPED"));
    }

    @Test
    void aSentenceThatMentionsAChapterIsNotAHeading() {
        chapter("Capítulo 1 — La llegada", 2);
        blocks.add(ManuscriptBlock.paragraph(blocks.size(),
                "Capítulo tras capítulo, ella leía en voz alta mientras la lluvia golpeaba los cristales del salón."));
        body(2);
        chapter("Capítulo 2 — El río", 2);

        DetectedOutline outline = detect(List.of());

        assertThat(outline.chapterCount()).isEqualTo(2);
    }

    @Test
    void numberingProblemsAreReported() {
        chapter("Capítulo 1 — Uno", 3);
        chapter("Capítulo 3 — Tres", 3);

        DetectedOutline outline = detect(List.of());

        assertThat(outline.chapterCount()).isEqualTo(2);
        List<SyncNotice> all = new ArrayList<>(outline.notices());
        outline.sections().forEach(s -> {
            all.addAll(s.notices());
            s.chapters().forEach(c -> all.addAll(c.notices()));
        });
        assertThat(has(all, "CHAPTER_NUMBERING")).isTrue();
    }

    @Test
    void theAdminCanMarkAndUnmarkChapters() {
        chapter("Capítulo 1 — Uno", 3);
        heading("Interludio", null, true);
        int interlude = blocks.size() - 1;
        body(3);
        chapter("Capítulo 2 — Dos", 3);
        int second = blocks.size() - 4;

        DetectedOutline marked = detect(List.of(new StructureOverride(interlude, StructureRole.CHAPTER),
                new StructureOverride(second, StructureRole.TEXT)));

        assertThat(titles(marked.sections().getFirst())).containsExactly("Uno", "Interludio");
        assertThat(marked.sections().getFirst().chapters().get(1).notices())
                .anyMatch(n -> n.code().equals("MARKED_BY_ADMIN"));
    }

    @Test
    void aDocumentWithoutStructureIsAnError() {
        body(20);

        DetectedOutline outline = detect(List.of());

        assertThat(outline.notices()).anyMatch(n -> n.code().equals("NO_STRUCTURE")
                && n.level() == NoticeLevel.ERROR);
    }

    @Test
    void twoProloguesAreAnError() {
        heading("Prólogo", "Heading 1", true);
        body(3);
        heading("Prólogo", "Heading 1", true);
        body(3);
        chapter("Capítulo 1 — Uno", 3);

        DetectedOutline outline = detect(List.of());

        assertThat(SyncComparer.hasErrors(outline)).isTrue();
    }

    @Test
    void chaptersWithoutBookGoToAnImplicitBook() {
        chapter("Capítulo 1 — Uno", 3);
        chapter("Capítulo 2 — Dos", 3);

        DetectedOutline outline = detect(List.of());

        assertThat(outline.sections()).hasSize(1);
        assertThat(outline.sections().getFirst().kind()).isEqualTo(SectionKind.BOOK);
        assertThat(outline.notices()).anyMatch(n -> n.code().equals("NO_BOOK_HEADINGS"));
    }

    // Formato de un manuscrito real: titulo del documento, PRÓLOGO con subtitulo, libros en mayusculas con raya y
    // capitulos en romanos con guion o raya.
    private void masterLayout(boolean styled) {
        line("Mi saga, el comienzo", styled ? "Title" : null);
        line("PRÓLOGO", styled ? "Heading 1" : null);
        line("El eco de un juramento", styled ? "Heading 2" : null);
        body(6);
        line("LIBRO I — LAS RUINAS DEL NORTE", styled ? "Heading 1" : null);
        for (String c : List.of("I - Una hija del norte", "II - El encuentro", "III — El camino")) {
            line("CAPÍTULO " + c, styled ? "Heading 2" : null);
            body(4);
        }
        line("LIBRO II — EL VIAJE DE LOS OLVIDADOS", styled ? "Heading 1" : null);
        for (String c : List.of("I — Más allá del mar", "II — Los hijos del alba")) {
            line("CAPÍTULO " + c, styled ? "Heading 2" : null);
            body(4);
        }
    }

    /** Con estilo de titulo, o un parrafo sin ningun formato (como sale de un PDF). */
    private void line(String text, String style) {
        if (style == null) {
            blocks.add(ManuscriptBlock.paragraph(blocks.size(), text));
        } else {
            heading(text, style, false);
        }
    }

    @Test
    void readsTheMasterLayoutWithStyles() {
        masterLayout(true);
        checkMasterLayout(detect(List.of()));
    }

    @Test
    void readsTheMasterLayoutWithoutStyles() {
        masterLayout(false);
        DetectedOutline outline = detect(List.of());
        checkMasterLayout(outline);
        // Sin estilos el subtitulo se deduce por su forma: queda un aviso para revisarlo.
        assertThat(outline.sections().getFirst().notices()).anyMatch(n -> n.code().equals("TITLE_FROM_NEXT_LINE"));
    }

    private void checkMasterLayout(DetectedOutline outline) {
        assertThat(outline.sections()).extracting(DetectedSection::kind)
                .containsExactly(SectionKind.PROLOGUE, SectionKind.BOOK, SectionKind.BOOK);
        DetectedSection prologue = outline.sections().getFirst();
        assertThat(prologue.title()).isEqualTo("El eco de un juramento");
        assertThat(titles(prologue)).containsExactly("El eco de un juramento");
        // El subtitulo no forma parte del texto.
        assertThat(texts.get(prologue.chapters().getFirst().key())).hasSize(6);
        assertThat(outline.sections().get(1).title()).isEqualTo("LAS RUINAS DEL NORTE");
        assertThat(titles(outline.sections().get(1))).containsExactly("Una hija del norte", "El encuentro", "El camino");
        assertThat(outline.sections().get(2).chapters()).extracting(DetectedChapter::declaredNumber)
                .containsExactly(1, 2);
        assertThat(outline.notices()).anyMatch(n -> n.code().equals("FRONT_MATTER_SKIPPED"))
                .noneMatch(n -> n.level() == NoticeLevel.ERROR);
        assertThat(outline.doubtful()).isEmpty();
    }

    @Test
    void aShortSentenceAfterAChapterHeadingStaysInTheText() {
        heading("Capítulo 1", null, true);
        blocks.add(ManuscriptBlock.paragraph(blocks.size(), "Llovía."));
        body(4);
        heading("Capítulo 2", null, true);
        blocks.add(ManuscriptBlock.paragraph(blocks.size(), "—No vuelvas —dijo ella"));
        body(4);

        DetectedOutline outline = detect(List.of());

        assertThat(titles(outline.sections().getFirst())).doesNotContain("Llovía.", "—No vuelvas —dijo ella");
        assertThat(outline.sections().getFirst().chapters()).allMatch(c -> texts.get(c.key()).size() == 5);
    }

    private void exported(String text, String style, Integer outline, double size) {
        blocks.add(new ManuscriptBlock(blocks.size(), BlockType.PARAGRAPH, List.of(ManuscriptRun.plain(text)), style,
                style, outline, null, size, false, false, null, null, null, null, null, List.of()));
    }

    @Test
    void aPlainSubtitleAfterAStyledHeadingIsItsTitle() {
        // Como sale de Google Docs: estilos con nivel de esquema, sin alinear, y el subtitulo en "Normal".
        exported("Mi saga, el comienzo", "Title", null, 2.36);
        exported("PRÓLOGO", "heading 1", 0, 1.27);
        exported("El eco de un juramento", "Normal", null, 1.0);
        body(6);
        exported("LIBRO I — LAS RUINAS DEL NORTE", "heading 1", 0, 1.27);
        exported("CAPÍTULO I - Una hija del norte", "heading 2", 1, 1.18);
        body(4);

        DetectedOutline outline = detect(List.of());

        DetectedSection prologue = outline.sections().getFirst();
        assertThat(prologue.title()).isEqualTo("El eco de un juramento");
        assertThat(titles(prologue)).containsExactly("El eco de un juramento");
        assertThat(texts.get(prologue.chapters().getFirst().key())).hasSize(6);
    }
}

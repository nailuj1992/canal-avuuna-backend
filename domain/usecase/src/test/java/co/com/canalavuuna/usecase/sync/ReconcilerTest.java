package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.sync.ItemKind;
import co.com.canalavuuna.model.sync.ItemStatus;
import co.com.canalavuuna.model.sync.MatchingThresholds;
import co.com.canalavuuna.model.sync.SectionKind;
import co.com.canalavuuna.model.sync.SyncDecision;
import co.com.canalavuuna.model.sync.SyncItem;
import co.com.canalavuuna.model.sync.SyncNotice;
import co.com.canalavuuna.usecase.sync.Reconciler.DocBook;
import co.com.canalavuuna.usecase.sync.Reconciler.DocChapter;
import co.com.canalavuuna.usecase.sync.Reconciler.WebBook;
import co.com.canalavuuna.usecase.sync.Reconciler.WebChapter;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReconcilerTest {

    private static final Instant UPDATED = Instant.parse("2026-12-01T00:00:00Z");
    private final Reconciler reconciler = new Reconciler(MatchingThresholds.DEFAULTS);
    private final UUID bookId = UUID.randomUUID();

    private final String t1 = Texts.words(1, 400);
    private final String t2 = Texts.words(2, 600);
    private final String t3 = Texts.words(3, 500);

    // ------------------------------------------------------------------------------------------------- ayudas

    private int docSeq;

    private DocChapter doc(int ordinal, String title, String text) {
        return doc(ordinal, title, text, null);
    }

    private DocChapter doc(int ordinal, String title, String text, String anchor) {
        return new DocChapter("c" + (++docSeq), ordinal, ordinal, title, anchor, SyncText.countWords(text),
                Hashes.sha256(text), Set.of(), TextFingerprint.of(text), List.of());
    }

    private WebChapter web(int number, String title, String text) {
        return web(UUID.randomUUID(), number, title, text, "PUBLISHED");
    }

    private WebChapter web(UUID id, int number, String title, String text, String publication) {
        return new WebChapter(id, bookId, title, SyncText.slugify(title, 80), number, 3, publication,
                SyncText.countWords(text), Hashes.sha256(text), Set.of(), TextFingerprint.of(text));
    }

    private List<DocBook> docBook(DocChapter... chapters) {
        return List.of(new DocBook("s1", SectionKind.BOOK, 1, "El comienzo", List.of(chapters), List.of()));
    }

    private List<WebBook> webBook(WebChapter... chapters) {
        return List.of(new WebBook(bookId, BookKind.BOOK, 1, "El comienzo", UPDATED, List.of(chapters)));
    }

    private Reconciler.Result run(List<DocBook> doc, List<WebBook> web) {
        return reconciler.reconcile(doc, web, Map.of());
    }

    private static SyncItem item(Reconciler.Result result, String key) {
        return result.items().stream().filter(i -> i.key().equals(key)).findFirst().orElseThrow();
    }

    private static List<SyncItem> chapters(Reconciler.Result result) {
        return result.items().stream().filter(i -> i.kind() == ItemKind.CHAPTER).toList();
    }

    private static boolean has(SyncItem item, String code) {
        return item.notices().stream().map(SyncNotice::code).anyMatch(code::equals);
    }

    // ------------------------------------------------------------------------------------------------- pruebas

    @Test
    void sameDocumentChangesNothing() {
        Reconciler.Result result = run(docBook(doc(1, "Uno", t1), doc(2, "Dos", t2)),
                webBook(web(1, "Uno", t1), web(2, "Dos", t2)));

        assertThat(result.items()).extracting(SyncItem::status).containsOnly(ItemStatus.UNCHANGED);
        assertThat(result.items()).noneMatch(SyncItem::included);
        assertThat(result.orderDiffers()).isFalse();
    }

    @Test
    void renamedChapterKeepsItsAddressUnlessAsked() {
        WebChapter current = web(1, "Uno", t1);
        Reconciler.Result result = run(docBook(doc(1, "El primer día", t1)), webBook(current));

        SyncItem chapter = item(result, "c1");
        assertThat(chapter.status()).isEqualTo(ItemStatus.MODIFIED);
        assertThat(chapter.targetId()).isEqualTo(current.id());
        assertThat(chapter.included()).isTrue();
        assertThat(chapter.updateSlug()).isFalse();
        assertThat(chapter.changes().slugTo()).isEqualTo("uno");
        assertThat(has(chapter, "SLUG_KEPT")).isTrue();
    }

    @Test
    void renameWithNewAddressWarnsWhenPublished() {
        WebChapter current = web(1, "Uno", t1);
        Reconciler.Result result = reconciler.reconcile(docBook(doc(1, "El primer día", t1)), webBook(current),
                Map.of("c1", new SyncDecision("c1", null, null, true)));

        SyncItem chapter = item(result, "c1");
        assertThat(chapter.updateSlug()).isTrue();
        assertThat(chapter.changes().slugTo()).isEqualTo("el-primer-dia");
        assertThat(has(chapter, "PUBLISHED_SLUG_CHANGES")).isTrue();
    }

    @Test
    void minorEditIsAModification() {
        WebChapter current = web(2, "Dos", t2);
        Reconciler.Result result = run(docBook(doc(1, "Uno", t1), doc(2, "Dos", Texts.edit(t2, 40, 9))),
                webBook(web(1, "Uno", t1), current));

        SyncItem chapter = item(result, "c2");
        assertThat(chapter.status()).isEqualTo(ItemStatus.MODIFIED);
        assertThat(chapter.targetId()).isEqualTo(current.id());
        assertThat(chapter.changes().contentChanged()).isTrue();
        assertThat(chapter.included()).isTrue();
    }

    @Test
    void majorRewriteWithSameTitleAsksInsteadOfOverwriting() {
        Reconciler.Result result = run(docBook(doc(1, "Uno", t1), doc(2, "Dos", Texts.words(99, 600))),
                webBook(web(1, "Uno", t1), web(2, "Dos", t2)));

        SyncItem chapter = item(result, "c2");
        assertThat(chapter.status()).isEqualTo(ItemStatus.CONFLICT);
        assertThat(chapter.included()).isFalse();
        assertThat(chapter.targetId()).isNull();
        assertThat(chapter.candidates()).isNotEmpty();
    }

    @Test
    void insertedChapterInTheMiddleIsNewAndTheRestStillMatch() {
        WebChapter one = web(1, "Uno", t1);
        WebChapter two = web(2, "Dos", t2);
        WebChapter three = web(3, "Tres", t3);
        String inserted = Texts.words(50, 450);
        Reconciler.Result result = run(
                docBook(doc(1, "Uno", t1), doc(2, "Interludio", inserted), doc(3, "Dos", t2), doc(4, "Tres", t3)),
                webBook(one, two, three));

        assertThat(item(result, "c1").targetId()).isEqualTo(one.id());
        assertThat(item(result, "c3").targetId()).isEqualTo(two.id());
        assertThat(item(result, "c4").targetId()).isEqualTo(three.id());
        assertThat(List.of(item(result, "c1"), item(result, "c3"), item(result, "c4")))
                .extracting(SyncItem::status).containsOnly(ItemStatus.UNCHANGED);
        SyncItem created = item(result, "c2");
        assertThat(created.status()).isEqualTo(ItemStatus.NEW);
        assertThat(created.included()).isTrue();
        assertThat(has(created, "APPENDED_AT_END")).isTrue();
        assertThat(result.orderDiffers()).isFalse();
    }

    @Test
    void renumberedChaptersAreMatchedByText() {
        // El documento perdio el capitulo 1: los demas cambian de numero pero no de texto ni titulo.
        WebChapter two = web(2, "Dos", t2);
        WebChapter three = web(3, "Tres", t3);
        Reconciler.Result result = run(docBook(doc(1, "Dos", t2), doc(2, "Tres", t3)),
                webBook(web(1, "Uno", t1), two, three));

        assertThat(item(result, "c1").targetId()).isEqualTo(two.id());
        assertThat(item(result, "c2").targetId()).isEqualTo(three.id());
        assertThat(result.items()).filteredOn(i -> i.status() == ItemStatus.ABSENT).hasSize(1)
                .allMatch(i -> !i.included());
    }

    @Test
    void splitChapterIsAConflictForEveryPart() {
        Reconciler.Result result = run(
                docBook(doc(1, "Uno", t1), doc(2, "Dos (I)", Texts.firstHalf(t2)),
                        doc(3, "Dos (II)", Texts.secondHalf(t2))),
                webBook(web(1, "Uno", t1), web(2, "Dos", t2)));

        for (String key : List.of("c2", "c3")) {
            SyncItem part = item(result, key);
            assertThat(part.status()).isEqualTo(ItemStatus.CONFLICT);
            assertThat(part.included()).isFalse();
            assertThat(has(part, "POSSIBLE_SPLIT")).isTrue();
        }
        assertThat(item(result, "c1").status()).isEqualTo(ItemStatus.UNCHANGED);
    }

    @Test
    void mergedChaptersAreAConflict() {
        Reconciler.Result result = run(docBook(doc(1, "Uno", t1), doc(2, "Dos y tres", t2 + " " + t3)),
                webBook(web(1, "Uno", t1), web(2, "Dos", t2), web(3, "Tres", t3)));

        SyncItem merged = item(result, "c2");
        assertThat(merged.status()).isEqualTo(ItemStatus.CONFLICT);
        assertThat(merged.included()).isFalse();
        assertThat(has(merged, "POSSIBLE_MERGE")).isTrue();
        assertThat(result.items()).filteredOn(i -> i.status() == ItemStatus.ABSENT).hasSize(2);
    }

    @Test
    void lowSimilarityWithAReasonableCandidateIsNeverCreatedSilently() {
        // Un tercio del texto se conserva y el titulo cambio: no es seguro que sea el mismo, ni que sea otro.
        String partly = String.join(" ", Texts.firstHalf(Texts.firstHalf(t2)), Texts.words(77, 450));
        Reconciler.Result result = run(docBook(doc(1, "Uno", t1), doc(2, "Otra cosa", partly)),
                webBook(web(1, "Uno", t1), web(2, "Dos", t2)));

        SyncItem chapter = item(result, "c2");
        assertThat(chapter.status()).isEqualTo(ItemStatus.CONFLICT);
        assertThat(chapter.included()).isFalse();
        assertThat(chapter.candidates()).isNotEmpty();
    }

    @Test
    void reallyNewChapterWithoutCandidatesIsCreated() {
        Reconciler.Result result = run(docBook(doc(1, "Uno", t1), doc(2, "Nuevo", Texts.words(60, 300))),
                webBook(web(1, "Uno", t1)));

        assertThat(item(result, "c2").status()).isEqualTo(ItemStatus.NEW);
        assertThat(item(result, "c2").included()).isTrue();
    }

    @Test
    void chapterOnlyInTheWebIsAbsentAndNeverIncluded() {
        WebChapter extra = web(2, "Dos", t2);
        Reconciler.Result result = run(docBook(doc(1, "Uno", t1)), webBook(web(1, "Uno", t1), extra));

        SyncItem absent = item(result, "a-" + extra.id());
        assertThat(absent.status()).isEqualTo(ItemStatus.ABSENT);
        assertThat(absent.included()).isFalse();
    }

    @Test
    void stricterThresholdsAskMore() {
        MatchingThresholds strict = new MatchingThresholds(0.6, 0.25, 0.15, 0.65, 0.95, 0.1, 0.2, 0.8, 0.6, 30,
                0.5);
        String edited = Texts.edit(t2, 40, 3);
        List<DocBook> doc = docBook(doc(1, "Dos", edited));
        List<WebBook> web = webBook(web(1, "Dos", t2));

        assertThat(chapters(new Reconciler(MatchingThresholds.DEFAULTS).reconcile(doc, web, Map.of())).getFirst()
                .status()).isEqualTo(ItemStatus.MODIFIED);
        assertThat(chapters(new Reconciler(strict).reconcile(doc, web, Map.of())).getFirst().status())
                .isEqualTo(ItemStatus.CONFLICT);
    }

    @Test
    void adminResolvesAConflictByChoosingTheChapter() {
        WebChapter two = web(2, "Dos", t2);
        List<DocBook> doc = docBook(doc(1, "Uno", t1), doc(2, "Dos", Texts.words(99, 600)));
        Reconciler.Result result = reconciler.reconcile(doc, webBook(web(1, "Uno", t1), two),
                Map.of("c2", new SyncDecision("c2", null, two.id().toString(), null)));

        SyncItem chapter = item(result, "c2");
        assertThat(chapter.status()).isEqualTo(ItemStatus.MODIFIED);
        assertThat(chapter.targetId()).isEqualTo(two.id());
        assertThat(chapter.included()).isTrue();
        assertThat(has(chapter, "MATCHED_BY_ADMIN")).isTrue();
    }

    @Test
    void adminCanCreateDespiteCandidatesAndIsWarned() {
        List<DocBook> doc = docBook(doc(1, "Uno", t1), doc(2, "Dos", Texts.words(99, 600)));
        Reconciler.Result result = reconciler.reconcile(doc, webBook(web(1, "Uno", t1), web(2, "Dos", t2)),
                Map.of("c2", new SyncDecision("c2", null, SyncDecision.NEW, null)));

        SyncItem chapter = item(result, "c2");
        assertThat(chapter.status()).isEqualTo(ItemStatus.NEW);
        assertThat(has(chapter, "CREATED_DESPITE_CANDIDATES")).isTrue();
        assertThat(result.items()).anyMatch(i -> i.status() == ItemStatus.ABSENT && "Dos".equals(i.title()));
    }

    @Test
    void adminCanExcludeAChange() {
        Reconciler.Result result = reconciler.reconcile(docBook(doc(1, "Uno", Texts.edit(t1, 40, 2))),
                webBook(web(1, "Uno", t1)), Map.of("c1", new SyncDecision("c1", false, null, null)));

        assertThat(item(result, "c1").status()).isEqualTo(ItemStatus.MODIFIED);
        assertThat(item(result, "c1").included()).isFalse();
        assertThat(item(result, "c1").notices()).anyMatch(n -> n.code().equals(Reconciler.EXCLUDED_BY_ADMIN));
    }

    @Test
    void emptyingAPublishedChapterIsAnError() {
        WebChapter published = web(UUID.randomUUID(), 1, "Uno", t1, "PUBLISHED");
        DocChapter empty = new DocChapter("c1", 1, 1, "Uno", null, 0, Hashes.sha256(""), Set.of(),
                TextFingerprint.of(""), List.of());
        Reconciler.Result result = run(docBook(empty), webBook(published));

        SyncItem chapter = item(result, "c1");
        assertThat(chapter.included()).isFalse();
        assertThat(chapter.hasErrors()).isTrue();
    }

    @Test
    void largeCutIsAskedAndWarnedWhenConfirmed() {
        WebChapter current = web(1, "Dos", t2);
        List<DocBook> doc = docBook(doc(1, "Dos", Texts.firstHalf(Texts.firstHalf(t2))));

        assertThat(chapters(run(doc, webBook(current))).getFirst().status()).isEqualTo(ItemStatus.CONFLICT);
        SyncItem confirmed = chapters(reconciler.reconcile(doc, webBook(current),
                Map.of("c1", new SyncDecision("c1", null, current.id().toString(), null)))).getFirst();
        assertThat(confirmed.status()).isEqualTo(ItemStatus.MODIFIED);
        assertThat(has(confirmed, "LARGE_WORD_DROP")).isTrue();
    }

    @Test
    void anchorMatchesEvenWithANewTitleAndText() {
        WebChapter current = web(1, "Uno", t1);
        Reconciler.Result result = run(docBook(doc(1, "Otro", Texts.words(5, 300), "ca-" + current.id())),
                webBook(current));

        SyncItem chapter = item(result, "c1");
        assertThat(chapter.targetId()).isEqualTo(current.id());
        assertThat(has(chapter, "MATCHED_BY_ANCHOR")).isTrue();
    }

    @Test
    void booksAreMatchedByNumberAndRenamedOnlyWhenTheTitleChanges() {
        List<DocBook> doc = List.of(new DocBook("s1", SectionKind.BOOK, 1, "Un comienzo nuevo",
                List.of(doc(1, "Uno", t1)), List.of()));
        Reconciler.Result result = run(doc, webBook(web(1, "Uno", t1)));

        SyncItem book = item(result, "s1");
        assertThat(book.status()).isEqualTo(ItemStatus.MODIFIED);
        assertThat(book.targetId()).isEqualTo(bookId);
        assertThat(book.included()).isTrue();
    }

    @Test
    void newBookAndPrologueAreCreated() {
        List<DocBook> doc = new ArrayList<>();
        doc.add(new DocBook("s1", SectionKind.PROLOGUE, null, null, List.of(doc(1, "Prólogo", t3)), List.of()));
        doc.add(new DocBook("s2", SectionKind.BOOK, 1, "El comienzo", List.of(doc(1, "Uno", t1)), List.of()));
        doc.add(new DocBook("s3", SectionKind.BOOK, 2, "La caída", List.of(doc(1, "Otro", Texts.words(8, 300))),
                List.of()));
        Reconciler.Result result = run(doc, webBook(web(1, "Uno", t1)));

        assertThat(item(result, "s1").status()).isEqualTo(ItemStatus.NEW);
        assertThat(item(result, "s2").status()).isEqualTo(ItemStatus.UNCHANGED);
        assertThat(item(result, "s3").status()).isEqualTo(ItemStatus.NEW);
        assertThat(chapters(result)).filteredOn(i -> i.status() == ItemStatus.NEW).hasSize(2)
                .allMatch(SyncItem::included);
    }

    @Test
    void bookTitleInCapitalsIsNotARename() {
        List<DocBook> doc = List.of(new DocBook("s1", SectionKind.BOOK, 1, "EL COMIENZO",
                List.of(doc(1, "Uno", t1)), List.of()));
        Reconciler.Result result = run(doc, webBook(web(1, "Uno", t1)));

        assertThat(item(result, "s1").status()).isEqualTo(ItemStatus.UNCHANGED);
        assertThat(item(result, "s1").included()).isFalse();
    }
}

package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.sync.ItemKind;
import co.com.canalavuuna.model.sync.ItemStatus;
import co.com.canalavuuna.model.sync.OrderChange;
import co.com.canalavuuna.model.sync.OrderEntry;
import co.com.canalavuuna.model.sync.SectionKind;
import co.com.canalavuuna.model.sync.SyncItem;
import co.com.canalavuuna.model.sync.SyncNotice;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OrderProposerTest {

    private final Map<String, UUID> ids = new HashMap<>();

    private UUID id(String name) {
        return ids.computeIfAbsent(name, n -> UUID.nameUUIDFromBytes(n.getBytes()));
    }

    // ------------------------------------------------------------------------------------- escenario

    private Reconciler.WebChapter web(String title, UUID bookId, int number) {
        return new Reconciler.WebChapter(id(title), bookId, title, title.toLowerCase(), number, 1, "DRAFT", 10,
                "x", Set.of(), TextFingerprint.of(""));
    }

    private Reconciler.WebBook webBook(String title, BookKind kind, String... chapters) {
        List<Reconciler.WebChapter> list = new ArrayList<>();
        for (int i = 0; i < chapters.length; i++) {
            list.add(web(chapters[i], id(title), i + 1));
        }
        return new Reconciler.WebBook(id(title), kind, 0, title, Instant.EPOCH, list);
    }

    private static Reconciler.DocBook docBook(String key, SectionKind kind) {
        return new Reconciler.DocBook(key, kind, null, key, List.of(), List.of());
    }

    private SyncItem book(String key, String webTitle) {
        return item(key, ItemKind.BOOK, null, webTitle == null ? ItemStatus.NEW : ItemStatus.UNCHANGED,
                webTitle == null ? key : webTitle, webTitle == null ? null : id(webTitle), true, false);
    }

    /** Capitulo del documento emparejado con el de la web del mismo titulo. */
    private SyncItem matched(String parent, String title) {
        return item("k-" + title, ItemKind.CHAPTER, parent, ItemStatus.MODIFIED, title, id(title), true, false);
    }

    private SyncItem excluded(String parent, String title) {
        return item("k-" + title, ItemKind.CHAPTER, parent, ItemStatus.UNCHANGED, title, id(title), false, true);
    }

    private SyncItem created(String parent, String title) {
        return item("k-" + title, ItemKind.CHAPTER, parent, ItemStatus.NEW, title, null, true, false);
    }

    private SyncItem conflict(String parent, String title) {
        return item("k-" + title, ItemKind.CHAPTER, parent, ItemStatus.CONFLICT, title, null, false, false);
    }

    private static SyncItem item(String key, ItemKind kind, String parent, ItemStatus status, String title,
                                 UUID target, boolean included, boolean excludedByAdmin) {
        List<SyncNotice> notices = excludedByAdmin ? List.of(SyncNotice.info(Reconciler.EXCLUDED_BY_ADMIN, null))
                : List.of();
        return new SyncItem(key, kind, status, parent, title, null, target, title, null, null, null, null, List.of(),
                included, false, null, notices);
    }

    private List<OrderChange> propose(List<Reconciler.WebBook> web, List<SyncItem> items) {
        List<Reconciler.DocBook> doc = items.stream().filter(i -> i.kind() == ItemKind.BOOK)
                .map(i -> docBook(i.key(), i.key().startsWith("pro") ? SectionKind.PROLOGUE : SectionKind.BOOK))
                .toList();
        return OrderProposer.propose(doc, web, items);
    }

    private static List<String> titles(List<OrderEntry> entries) {
        return entries.stream().map(OrderEntry::title).toList();
    }

    // ------------------------------------------------------------------------------------- pruebas

    @Test
    void sameOrderWithNewChaptersAtTheEndProposesNothing() {
        List<Reconciler.WebBook> web = List.of(webBook("L1", BookKind.BOOK, "A", "B"));
        List<SyncItem> items = List.of(book("b1", "L1"), matched("b1", "A"), matched("b1", "B"),
                created("b1", "C"));

        assertThat(propose(web, items)).isEmpty();
    }

    @Test
    void swappedChaptersAreProposedInTheDocumentOrder() {
        List<Reconciler.WebBook> web = List.of(webBook("L1", BookKind.BOOK, "A", "B", "C"));
        List<SyncItem> items = List.of(book("b1", "L1"), matched("b1", "C"), matched("b1", "A"),
                matched("b1", "B"));

        List<OrderChange> changes = propose(web, items);

        assertThat(changes).hasSize(1);
        OrderChange change = changes.getFirst();
        assertThat(change.kind()).isEqualTo(ItemKind.CHAPTER);
        assertThat(change.parentId()).isEqualTo(id("L1"));
        assertThat(titles(change.current())).containsExactly("A", "B", "C");
        assertThat(titles(change.proposed())).containsExactly("C", "A", "B");
        assertThat(change.proposed().getFirst().itemKey()).isEqualTo("k-C");
    }

    @Test
    void chaptersMissingFromTheDocumentKeepTheirPlace() {
        List<Reconciler.WebBook> web = List.of(webBook("L1", BookKind.BOOK, "A", "X", "B"));
        List<SyncItem> items = List.of(book("b1", "L1"), matched("b1", "B"), matched("b1", "A"));

        OrderChange change = propose(web, items).getFirst();

        assertThat(titles(change.proposed())).containsExactly("B", "X", "A");
        assertThat(change.proposed().get(1).itemKey()).isNull();
    }

    @Test
    void excludedChaptersAndConflictsNeverMove() {
        List<Reconciler.WebBook> web = List.of(webBook("L1", BookKind.BOOK, "A", "B", "C"));
        List<SyncItem> items = List.of(book("b1", "L1"), matched("b1", "C"), excluded("b1", "B"),
                conflict("b1", "Z"), matched("b1", "A"));

        OrderChange change = propose(web, items).getFirst();

        assertThat(titles(change.proposed())).containsExactly("C", "B", "A");
    }

    @Test
    void onlyExcludedChaptersOutOfOrderProposesNothing() {
        List<Reconciler.WebBook> web = List.of(webBook("L1", BookKind.BOOK, "A", "B"));
        List<SyncItem> items = List.of(book("b1", "L1"), excluded("b1", "B"), matched("b1", "A"));

        assertThat(propose(web, items)).isEmpty();
    }

    @Test
    void anIntermediateInsertionGoesAfterWhatPrecedesItInTheDocument() {
        List<Reconciler.WebBook> web = List.of(webBook("L1", BookKind.BOOK, "A", "B", "C"));
        List<SyncItem> items = List.of(book("b1", "L1"), matched("b1", "A"), created("b1", "N"),
                created("b1", "M"), matched("b1", "B"), matched("b1", "C"));

        OrderChange change = propose(web, items).getFirst();

        assertThat(titles(change.proposed())).containsExactly("A", "N", "M", "B", "C");
        assertThat(change.proposed().get(1).id()).isNull();
        assertThat(titles(change.current())).containsExactly("A", "B", "C");
    }

    @Test
    void aNewFirstChapterGoesBeforeTheFollowingOne() {
        List<Reconciler.WebBook> web = List.of(webBook("L1", BookKind.BOOK, "X", "A"));
        List<SyncItem> items = List.of(book("b1", "L1"), created("b1", "N"), matched("b1", "A"));

        OrderChange change = propose(web, items).getFirst();

        assertThat(titles(change.proposed())).containsExactly("X", "N", "A");
    }

    @Test
    void booksAreReorderedButThePrologueNeverMoves() {
        List<Reconciler.WebBook> web = List.of(webBook("P", BookKind.PROLOGUE, "p1"),
                webBook("L1", BookKind.BOOK), webBook("L2", BookKind.BOOK));
        List<SyncItem> items = List.of(book("pro", "P"), book("b2", "L2"), book("bn", null), book("b1", "L1"));

        List<OrderChange> changes = propose(web, items);

        assertThat(changes).hasSize(1);
        OrderChange change = changes.getFirst();
        assertThat(change.kind()).isEqualTo(ItemKind.BOOK);
        assertThat(titles(change.current())).containsExactly("L1", "L2");
        assertThat(titles(change.proposed())).containsExactly("L2", "bn", "L1");
    }

    @Test
    void chaptersOfAnExcludedBookAreNotReordered() {
        List<Reconciler.WebBook> web = List.of(webBook("L1", BookKind.BOOK, "A", "B"));
        SyncItem book = item("b1", ItemKind.BOOK, null, ItemStatus.MODIFIED, "L1", id("L1"), false, true);
        List<SyncItem> items = List.of(book, matched("b1", "B"), matched("b1", "A"));

        assertThat(propose(web, items)).isEmpty();
    }
}

package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.sync.ItemKind;
import co.com.canalavuuna.model.sync.OrderChange;
import co.com.canalavuuna.model.sync.OrderEntry;
import co.com.canalavuuna.model.sync.SyncPlan;
import co.com.canalavuuna.model.sync.exceptions.SyncException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReorderPlannerTest {

    private static final UUID STORY = UUID.randomUUID();
    private static final UUID BOOK = UUID.randomUUID();
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();

    private static ChapterSummary chapter(UUID id, int position) {
        return new ChapterSummary(id, BOOK, "t", "s-" + id, 10, position, Instant.EPOCH, Instant.EPOCH);
    }

    private static Book book(UUID id, BookKind kind, int position) {
        return Book.builder().id(id).storyId(STORY).kind(kind).title("t").slug("s-" + id).position(position)
                .createdAt(Instant.EPOCH).updatedAt(Instant.EPOCH).build();
    }

    private static OrderEntry existing(UUID id) {
        return new OrderEntry(id, null, "t");
    }

    @Test
    void movesOnlyWhatChangesAndGivesNewChaptersTheirPlace() {
        UUID created = UUID.randomUUID();
        // Posiciones con huecos (como quedan tras borrar): se renumeran desde 0.
        List<ChapterSummary> current = List.of(chapter(a, 0), chapter(b, 3), chapter(c, 7));
        SyncPlan.ChapterCreation draft = new SyncPlan.ChapterCreation(created, BOOK, "N", "n", "{}", 1, 8);
        ReorderPlanner planner = new ReorderPlanner(Map.of("k-N", created), List.of(), List.of(draft),
                id -> current);
        OrderChange change = new OrderChange(ItemKind.CHAPTER, "b1", BOOK, "L", List.of(existing(a), existing(b),
                existing(c)), List.of(existing(a), new OrderEntry(null, "k-N", "N"), existing(c), existing(b)));

        planner.apply(List.of(change), STORY, List.of());

        assertThat(planner.chapters()).singleElement().extracting(SyncPlan.ChapterCreation::position).isEqualTo(1);
        // a sigue en 0 y b en 3: solo c se mueve.
        assertThat(planner.moves().chapters()).containsExactly(new SyncPlan.PositionMove(c, BOOK, 7, 2));
        assertThat(planner.movedIds()).containsExactly(c);
    }

    @Test
    void refusesWhenTheChaptersAreNotTheOnesSeenInTheAnalysis() {
        List<ChapterSummary> current = List.of(chapter(b, 0), chapter(a, 1));
        ReorderPlanner planner = new ReorderPlanner(Map.of(), List.of(), List.of(), id -> current);
        OrderChange change = new OrderChange(ItemKind.CHAPTER, "b1", BOOK, "L", List.of(existing(a), existing(b)),
                List.of(existing(b), existing(a)));

        assertThatThrownBy(() -> planner.apply(List.of(change), STORY, List.of()))
                .isInstanceOf(SyncException.class);
    }

    @Test
    void booksAreRenumberedWithThePrologueFirstAndTheEpilogueLast() {
        UUID prologue = UUID.randomUUID();
        UUID epilogue = UUID.randomUUID();
        UUID created = UUID.randomUUID();
        List<Book> books = List.of(book(epilogue, BookKind.EPILOGUE, 0), book(a, BookKind.BOOK, 1),
                book(prologue, BookKind.PROLOGUE, 2), book(b, BookKind.BOOK, 3));
        SyncPlan.BookCreation draft = new SyncPlan.BookCreation(created, BookKind.BOOK, "N", "n", 4);
        ReorderPlanner planner = new ReorderPlanner(Map.of("bn", created), List.of(draft), List.of(),
                id -> List.of());
        OrderChange change = new OrderChange(ItemKind.BOOK, null, null, null, List.of(existing(a), existing(b)),
                List.of(existing(b), new OrderEntry(null, "bn", "N"), existing(a)));

        planner.apply(List.of(change), STORY, books);

        // Prologo 0, L2 1, nuevo 2, L1 3, epilogo 4.
        assertThat(planner.moves().books()).containsExactlyInAnyOrder(
                new SyncPlan.PositionMove(prologue, STORY, 2, 0), new SyncPlan.PositionMove(b, STORY, 3, 1),
                new SyncPlan.PositionMove(a, STORY, 1, 3), new SyncPlan.PositionMove(epilogue, STORY, 0, 4));
        assertThat(planner.books()).singleElement().extracting(SyncPlan.BookCreation::position).isEqualTo(2);
        assertThat(planner.movedIds()).containsExactlyInAnyOrder(prologue, a, b, epilogue);
    }
}

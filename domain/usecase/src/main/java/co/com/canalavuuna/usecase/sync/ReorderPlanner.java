package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.BookOrder;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.sync.ItemKind;
import co.com.canalavuuna.model.sync.OrderChange;
import co.com.canalavuuna.model.sync.OrderEntry;
import co.com.canalavuuna.model.sync.SyncPlan;
import co.com.canalavuuna.model.sync.exceptions.SyncException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Convierte el orden del documento que el administrador acepto en posiciones: renumera desde 0 los libros del relato
 * (el prologo primero y el epilogo al final, como el panel) y los capitulos de cada libro afectado, en el orden
 * propuesto. Lo nuevo recibe directamente su posicion; lo existente solo se mueve si su posicion cambia.
 *
 * <p>Antes comprueba que lo que hay en la web sea exactamente lo que se vio al analizar (los mismos ids en el mismo
 * orden): si no, no se aplica nada.</p>
 */
final class ReorderPlanner {

    private final Map<String, UUID> createdIds;
    private final Function<UUID, List<ChapterSummary>> summaries;
    private final Map<UUID, SyncPlan.BookCreation> newBooks = new LinkedHashMap<>();
    private final Map<UUID, SyncPlan.ChapterCreation> newChapters = new LinkedHashMap<>();
    private final List<SyncPlan.PositionMove> movedBooks = new ArrayList<>();
    private final List<SyncPlan.PositionMove> movedChapters = new ArrayList<>();

    /**
     * @param createdIds el id de cada libro y capitulo que se crea, por el {@code key} de su elemento
     * @param summaries  los capitulos actuales de un libro
     */
    ReorderPlanner(Map<String, UUID> createdIds, List<SyncPlan.BookCreation> books,
                   List<SyncPlan.ChapterCreation> chapters, Function<UUID, List<ChapterSummary>> summaries) {
        this.createdIds = createdIds;
        this.summaries = summaries;
        books.forEach(b -> newBooks.put(b.id(), b));
        chapters.forEach(c -> newChapters.put(c.id(), c));
    }

    void apply(List<OrderChange> changes, UUID storyId, List<Book> storyBooks) {
        for (OrderChange change : changes) {
            if (change.kind() == ItemKind.BOOK) {
                books(change, storyId, storyBooks);
            } else {
                chapters(change);
            }
        }
    }

    List<SyncPlan.BookCreation> books() {
        return List.copyOf(newBooks.values());
    }

    List<SyncPlan.ChapterCreation> chapters() {
        return List.copyOf(newChapters.values());
    }

    SyncPlan.Moves moves() {
        return new SyncPlan.Moves(movedBooks, movedChapters);
    }

    /** Ids de lo existente que cambia de posicion. */
    Set<UUID> movedIds() {
        Set<UUID> ids = new HashSet<>();
        movedBooks.forEach(m -> ids.add(m.id()));
        movedChapters.forEach(m -> ids.add(m.id()));
        return ids;
    }

    private void books(OrderChange change, UUID storyId, List<Book> storyBooks) {
        List<Book> reading = new ArrayList<>(storyBooks);
        reading.sort(BookOrder.READING);
        List<UUID> current = reading.stream().filter(b -> b.getKind() == BookKind.BOOK).map(Book::getId).toList();
        requireSame(current, change.current(), "the books changed after the analysis");
        Map<UUID, Integer> positions = new HashMap<>();
        reading.forEach(b -> positions.put(b.getId(), b.getPosition()));

        List<UUID> order = new ArrayList<>();
        reading.stream().filter(b -> b.getKind() == BookKind.PROLOGUE).forEach(b -> order.add(b.getId()));
        createdOf(BookKind.PROLOGUE).forEach(order::add);
        order.addAll(resolve(change.proposed()));
        createdOf(BookKind.BOOK).filter(id -> !order.contains(id)).forEach(order::add);
        reading.stream().filter(b -> b.getKind() == BookKind.EPILOGUE).forEach(b -> order.add(b.getId()));
        createdOf(BookKind.EPILOGUE).forEach(order::add);

        for (int i = 0; i < order.size(); i++) {
            UUID id = order.get(i);
            SyncPlan.BookCreation created = newBooks.get(id);
            if (created != null) {
                newBooks.put(id, new SyncPlan.BookCreation(id, created.kind(), created.title(), created.slug(), i));
            } else if (positions.get(id) != i) {
                movedBooks.add(new SyncPlan.PositionMove(id, storyId, positions.get(id), i));
            }
        }
    }

    private Stream<UUID> createdOf(BookKind kind) {
        return newBooks.values().stream().filter(b -> b.kind() == kind).map(SyncPlan.BookCreation::id);
    }

    private void chapters(OrderChange change) {
        UUID bookId = change.parentId();
        List<ChapterSummary> existing = new ArrayList<>(summaries.apply(bookId));
        existing.sort(Comparator.comparingInt(ChapterSummary::position));
        requireSame(existing.stream().map(ChapterSummary::id).toList(), change.current(),
                "the chapters changed after the analysis");
        Map<UUID, Integer> positions = new HashMap<>();
        existing.forEach(c -> positions.put(c.id(), c.position()));

        List<UUID> order = new ArrayList<>(resolve(change.proposed()));
        newChapters.values().stream().filter(c -> c.bookId().equals(bookId) && !order.contains(c.id()))
                .forEach(c -> order.add(c.id()));
        for (int i = 0; i < order.size(); i++) {
            UUID id = order.get(i);
            SyncPlan.ChapterCreation created = newChapters.get(id);
            if (created != null) {
                if (!created.bookId().equals(bookId)) {
                    throw SyncException.unresolved("a new chapter belongs to another book");
                }
                newChapters.put(id, new SyncPlan.ChapterCreation(id, bookId, created.title(), created.slug(),
                        created.content(), created.wordCount(), i));
            } else if (positions.get(id) != i) {
                movedChapters.add(new SyncPlan.PositionMove(id, bookId, positions.get(id), i));
            }
        }
    }

    /** Los ids del orden propuesto; lo nuevo que no se crea (excluido despues) se omite. */
    private List<UUID> resolve(List<OrderEntry> proposed) {
        List<UUID> ids = new ArrayList<>();
        for (OrderEntry entry : proposed) {
            UUID id = entry.id() != null ? entry.id() : createdIds.get(entry.itemKey());
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static void requireSame(List<UUID> actual, List<OrderEntry> expected, String message) {
        List<UUID> ids = expected.stream().map(OrderEntry::id).toList();
        if (!Objects.equals(actual, ids)) {
            throw SyncException.stale(message);
        }
    }
}

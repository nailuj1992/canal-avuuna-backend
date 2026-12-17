package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.sync.ItemKind;
import co.com.canalavuuna.model.sync.ItemStatus;
import co.com.canalavuuna.model.sync.OrderChange;
import co.com.canalavuuna.model.sync.OrderEntry;
import co.com.canalavuuna.model.sync.SectionKind;
import co.com.canalavuuna.model.sync.SyncItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Calcula los cambios de orden que propone el documento, para que el administrador los vea y decida. Es conservador:
 * <ul>
 *   <li>Solo se mueven libros y capitulos emparejados que no se excluyeron, y solo entre los lugares que ya ocupan: lo
 *   que el documento no trae (o el administrador excluyo) se queda exactamente donde esta.</li>
 *   <li>Los capitulos solo se ordenan dentro de su libro (nunca se mueven de libro). El prologo y el epilogo no se
 *   mueven.</li>
 *   <li>Lo nuevo se coloca junto a lo que lo precede en el documento (o antes de lo que lo sigue). Si lo nuevo queda
 *   entero al final y lo existente ya esta en orden, no hay cambio: es lo que pasa sin reorganizar.</li>
 * </ul>
 */
final class OrderProposer {

    /** Un elemento del documento, en su orden. */
    private record Doc(UUID id, String key, String title, boolean movable, boolean created) {
    }

    private OrderProposer() {
    }

    static List<OrderChange> propose(List<Reconciler.DocBook> doc, List<Reconciler.WebBook> web,
                                     List<SyncItem> items) {
        Map<String, SectionKind> kinds = new HashMap<>();
        doc.forEach(section -> kinds.put(section.key(), section.kind()));
        Map<UUID, Reconciler.WebBook> webBooks = new HashMap<>();
        web.forEach(book -> webBooks.put(book.id(), book));
        List<OrderChange> changes = new ArrayList<>();

        List<OrderEntry> currentBooks = web.stream().filter(b -> b.kind() == BookKind.BOOK)
                .map(b -> new OrderEntry(b.id(), null, b.title())).toList();
        List<Doc> docBooks = items.stream()
                .filter(i -> i.kind() == ItemKind.BOOK && kinds.get(i.key()) == SectionKind.BOOK)
                .map(OrderProposer::doc).flatMap(Optional::stream).toList();
        arrange(currentBooks, docBooks).ifPresent(proposed ->
                changes.add(new OrderChange(ItemKind.BOOK, null, null, null, currentBooks, proposed)));

        for (SyncItem book : items) {
            Reconciler.WebBook target = book.kind() == ItemKind.BOOK && book.targetId() != null
                    && book.status() != ItemStatus.ABSENT && !excluded(book) ? webBooks.get(book.targetId()) : null;
            if (target == null) {
                continue;
            }
            List<OrderEntry> current = target.chapters().stream()
                    .map(c -> new OrderEntry(c.id(), null, c.title())).toList();
            List<Doc> chapters = items.stream()
                    .filter(i -> i.kind() == ItemKind.CHAPTER && book.key().equals(i.parentKey()))
                    .map(OrderProposer::doc).flatMap(Optional::stream).toList();
            arrange(current, chapters).ifPresent(proposed -> changes.add(
                    new OrderChange(ItemKind.CHAPTER, book.key(), target.id(), target.title(), current, proposed)));
        }
        return changes;
    }

    /** El elemento como parte del orden del documento (vacio si no cuenta: conflicto, ausente o nuevo excluido). */
    private static Optional<Doc> doc(SyncItem item) {
        boolean matched = item.targetId() != null
                && (item.status() == ItemStatus.UNCHANGED || item.status() == ItemStatus.MODIFIED);
        if (matched) {
            return Optional.of(new Doc(item.targetId(), item.key(), item.title(), !excluded(item), false));
        }
        if (item.status() == ItemStatus.NEW && item.included()) {
            return Optional.of(new Doc(null, item.key(), item.title(), false, true));
        }
        return Optional.empty();
    }

    private static boolean excluded(SyncItem item) {
        return item.notices().stream().anyMatch(n -> Reconciler.EXCLUDED_BY_ADMIN.equals(n.code()));
    }

    /**
     * El orden propuesto, o vacio si coincide con lo que se haria sin reorganizar (lo existente igual y lo nuevo al
     * final).
     */
    private static Optional<List<OrderEntry>> arrange(List<OrderEntry> current, List<Doc> doc) {
        Set<UUID> present = new HashSet<>();
        current.forEach(e -> present.add(e.id()));
        Set<UUID> movable = new HashSet<>();
        List<Doc> docMovable = new ArrayList<>();
        for (Doc d : doc) {
            if (d.movable() && present.contains(d.id()) && movable.add(d.id())) {
                docMovable.add(d);
            }
        }
        Map<UUID, String> keys = new HashMap<>();
        doc.stream().filter(d -> d.id() != null).forEach(d -> keys.putIfAbsent(d.id(), d.key()));

        List<OrderEntry> result = new ArrayList<>();
        Iterator<Doc> next = docMovable.iterator();
        for (OrderEntry entry : current) {
            if (movable.contains(entry.id())) {
                Doc d = next.next();
                result.add(new OrderEntry(d.id(), d.key(), d.title()));
            } else {
                result.add(new OrderEntry(entry.id(), keys.get(entry.id()), entry.title()));
            }
        }
        List<OrderEntry> withoutReorder = new ArrayList<>(current.stream()
                .map(e -> new OrderEntry(e.id(), keys.get(e.id()), e.title())).toList());
        for (int i = 0; i < doc.size(); i++) {
            Doc d = doc.get(i);
            if (d.created()) {
                OrderEntry entry = new OrderEntry(null, d.key(), d.title());
                result.add(insertionPoint(result, doc, i), entry);
                withoutReorder.add(entry);
            }
        }
        return result.equals(withoutReorder) ? Optional.empty() : Optional.of(List.copyOf(result));
    }

    /** Despues de lo que lo precede en el documento; si nada lo precede, antes de lo que lo sigue; si no, al final. */
    private static int insertionPoint(List<OrderEntry> placed, List<Doc> doc, int index) {
        for (int j = index - 1; j >= 0; j--) {
            int at = indexOf(placed, doc.get(j));
            if (at >= 0) {
                return at + 1;
            }
        }
        for (int j = index + 1; j < doc.size(); j++) {
            int at = doc.get(j).id() == null ? -1 : indexOf(placed, doc.get(j));
            if (at >= 0) {
                return at;
            }
        }
        return placed.size();
    }

    private static int indexOf(List<OrderEntry> placed, Doc d) {
        for (int i = 0; i < placed.size(); i++) {
            OrderEntry e = placed.get(i);
            boolean same = d.id() != null ? d.id().equals(e.id()) : e.id() == null && Objects.equals(d.key(), e.itemKey());
            if (same) {
                return i;
            }
        }
        return -1;
    }
}

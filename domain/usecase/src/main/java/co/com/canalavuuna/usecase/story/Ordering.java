package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.story.exceptions.StoryOrderMismatchException;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Comprueba que un orden nuevo liste cada elemento actual exactamente una vez y lo devuelve en ese orden. */
final class Ordering {

    private Ordering() {
    }

    static <T> List<T> apply(List<T> current, List<UUID> orderedIds, Function<T, UUID> idOf) {
        if (orderedIds == null || orderedIds.size() != current.size()
                || new HashSet<>(orderedIds).size() != orderedIds.size()) {
            throw new StoryOrderMismatchException();
        }
        Map<UUID, T> byId = current.stream().collect(Collectors.toMap(idOf, Function.identity()));
        if (!byId.keySet().containsAll(orderedIds)) {
            throw new StoryOrderMismatchException();
        }
        return orderedIds.stream().map(byId::get).toList();
    }
}

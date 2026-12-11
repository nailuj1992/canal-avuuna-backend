package co.com.canalavuuna.usecase.link;

import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.link.exceptions.LinkOrderMismatchException;
import co.com.canalavuuna.model.link.gateways.SocialLinkRepository;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Aplica un orden nuevo a toda la lista. Exige cada enlace exactamente una vez: si otra pestaña creo o borro uno
 * mientras tanto, el orden recibido esta desactualizado y se rechaza en vez de dejar posiciones mezcladas.
 */
public class ReorderLinksUseCase {

    private final SocialLinkRepository repository;
    private final Clock clock;

    public ReorderLinksUseCase(SocialLinkRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public List<SocialLink> execute(List<UUID> orderedIds) {
        List<SocialLink> current = repository.findAllOrdered();
        if (orderedIds == null || orderedIds.size() != current.size()
                || new HashSet<>(orderedIds).size() != orderedIds.size()) {
            throw new LinkOrderMismatchException();
        }
        Map<UUID, SocialLink> byId = current.stream()
                .collect(Collectors.toMap(SocialLink::getId, Function.identity()));
        if (!byId.keySet().containsAll(orderedIds)) {
            throw new LinkOrderMismatchException();
        }
        var now = clock.instant();
        List<SocialLink> reordered = new ArrayList<>(orderedIds.size());
        for (int i = 0; i < orderedIds.size(); i++) {
            SocialLink link = byId.get(orderedIds.get(i));
            link.moveTo(i, now);
            reordered.add(link);
        }
        repository.saveAll(reordered);
        return reordered;
    }
}

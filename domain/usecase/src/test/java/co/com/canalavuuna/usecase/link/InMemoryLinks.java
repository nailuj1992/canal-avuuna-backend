package co.com.canalavuuna.usecase.link;

import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.link.gateways.SocialLinkRepository;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class InMemoryLinks implements SocialLinkRepository {

    final Map<UUID, SocialLink> byId = new LinkedHashMap<>();
    int saveAllCalls;

    @Override
    public List<SocialLink> findAllOrdered() {
        return byId.values().stream()
                .sorted(Comparator.comparingInt(SocialLink::getPosition).thenComparing(SocialLink::getCreatedAt))
                .toList();
    }

    @Override
    public Optional<SocialLink> findById(UUID id) {
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public SocialLink save(SocialLink link) {
        byId.put(link.getId(), link);
        return link;
    }

    @Override
    public void saveAll(List<SocialLink> links) {
        saveAllCalls++;
        links.forEach(this::save);
    }

    @Override
    public void deleteById(UUID id) {
        byId.remove(id);
    }
}

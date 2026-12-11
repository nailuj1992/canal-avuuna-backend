package co.com.canalavuuna.persistence.link;

import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.link.gateways.SocialLinkRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class SocialLinkRepositoryAdapter implements SocialLinkRepository {

    private final SocialLinkJpaRepository jpa;

    public SocialLinkRepositoryAdapter(SocialLinkJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SocialLink> findAllOrdered() {
        return jpa.findAllByOrderByPositionAscCreatedAtAsc().stream()
                .map(SocialLinkRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SocialLink> findById(UUID id) {
        return jpa.findById(id).map(SocialLinkRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public SocialLink save(SocialLink link) {
        SocialLinkEntity entity = jpa.findById(link.getId()).orElseGet(SocialLinkEntity::new);
        copy(link, entity);
        return toDomain(jpa.save(entity));
    }

    /** Todo en una transaccion: un reordenamiento queda completo o no se aplica. */
    @Override
    @Transactional
    public void saveAll(List<SocialLink> links) {
        Map<UUID, SocialLinkEntity> existing = jpa.findAllById(links.stream().map(SocialLink::getId).toList())
                .stream().collect(Collectors.toMap(SocialLinkEntity::getId, Function.identity()));
        List<SocialLinkEntity> entities = links.stream().map(link -> {
            SocialLinkEntity entity = existing.getOrDefault(link.getId(), new SocialLinkEntity());
            copy(link, entity);
            return entity;
        }).toList();
        jpa.saveAll(entities);
    }

    @Override
    @Transactional
    public void deleteById(UUID id) {
        jpa.deleteById(id);
    }

    private static void copy(SocialLink link, SocialLinkEntity entity) {
        entity.setId(link.getId());
        entity.setPlatform(link.getPlatform());
        entity.setLabel(link.getLabel());
        entity.setUrl(link.getUrl());
        entity.setDescription(link.getDescription());
        entity.setVisible(link.isVisible());
        entity.setPosition(link.getPosition());
        entity.setCreatedAt(link.getCreatedAt());
        entity.setUpdatedAt(link.getUpdatedAt());
    }

    static SocialLink toDomain(SocialLinkEntity entity) {
        return SocialLink.builder()
                .id(entity.getId())
                .platform(entity.getPlatform())
                .label(entity.getLabel())
                .url(entity.getUrl())
                .description(entity.getDescription())
                .visible(entity.isVisible())
                .position(entity.getPosition())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}

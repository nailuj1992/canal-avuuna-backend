package co.com.canalavuuna.persistence.adaptation;

import co.com.canalavuuna.model.adaptation.MetadataAdaptation;
import co.com.canalavuuna.model.adaptation.MetadataKind;
import co.com.canalavuuna.model.adaptation.MetadataText;
import co.com.canalavuuna.model.adaptation.RevisionOrigin;
import co.com.canalavuuna.model.adaptation.gateways.MetadataAdaptationRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MetadataAdaptationRepositoryAdapter implements MetadataAdaptationRepository {

    private final MetadataAdaptationJpaRepository jpa;

    public MetadataAdaptationRepositoryAdapter(MetadataAdaptationJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MetadataAdaptation> findByIds(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jpa.findAllById(ids).stream().map(MetadataAdaptationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MetadataAdaptation> find(MetadataKind kind, UUID entityId, String targetLocale) {
        return jpa.findByEntityTypeAndEntityIdAndTargetLocale(kind.name(), entityId, targetLocale)
                .map(MetadataAdaptationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MetadataAdaptation> findByEntities(MetadataKind kind, Collection<UUID> entityIds,
                                                   String targetLocale) {
        if (entityIds.isEmpty()) {
            return List.of();
        }
        return jpa.findByEntityTypeAndEntityIdInAndTargetLocale(kind.name(), entityIds, targetLocale).stream()
                .map(MetadataAdaptationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional
    public MetadataAdaptation createIfAbsent(MetadataAdaptation a) {
        jpa.insertIfAbsent(a.getId(), a.getKind().name(), a.getEntityId(), a.getTargetLocale(), a.getCreatedAt());
        return jpa.findByEntityTypeAndEntityIdAndTargetLocale(a.getKind().name(), a.getEntityId(),
                a.getTargetLocale()).map(MetadataAdaptationRepositoryAdapter::toDomain).orElseThrow();
    }

    @Override
    @Transactional
    public boolean save(MetadataAdaptation a, int expectedLock) {
        MetadataAdaptationEntity e = new MetadataAdaptationEntity();
        e.setId(a.getId());
        if (a.getProposed() != null) {
            e.setProposedSourceTitle(a.getProposedSource().title());
            e.setProposedSourceDescription(a.getProposedSource().description());
            e.setProposedTitle(a.getProposed().title());
            e.setProposedDescription(a.getProposed().description());
            e.setProposedOrigin(a.getProposedOrigin() == null ? null : a.getProposedOrigin().name());
            e.setProposedAt(a.getProposedAt());
        }
        if (a.getPublished() != null) {
            e.setPublishedSourceTitle(a.getPublishedSource().title());
            e.setPublishedSourceDescription(a.getPublishedSource().description());
            e.setPublishedTitle(a.getPublished().title());
            e.setPublishedDescription(a.getPublished().description());
            e.setPublishedAt(a.getPublishedAt());
        }
        e.setLockVersion(a.getLockVersion());
        e.setUpdatedAt(a.getUpdatedAt());
        return jpa.updateIfLock(e, expectedLock) == 1;
    }

    static MetadataAdaptation toDomain(MetadataAdaptationEntity e) {
        boolean proposed = e.getProposedTitle() != null;
        boolean published = e.getPublishedTitle() != null;
        return MetadataAdaptation.builder().id(e.getId()).kind(MetadataKind.valueOf(e.getEntityType()))
                .entityId(e.getEntityId()).targetLocale(e.getTargetLocale())
                .proposedSource(proposed ? new MetadataText(e.getProposedSourceTitle(),
                        e.getProposedSourceDescription()) : null)
                .proposed(proposed ? new MetadataText(e.getProposedTitle(), e.getProposedDescription()) : null)
                .proposedOrigin(proposed && e.getProposedOrigin() != null
                        ? RevisionOrigin.valueOf(e.getProposedOrigin()) : null)
                .proposedAt(proposed ? e.getProposedAt() : null)
                .publishedSource(published ? new MetadataText(e.getPublishedSourceTitle(),
                        e.getPublishedSourceDescription()) : null)
                .published(published ? new MetadataText(e.getPublishedTitle(), e.getPublishedDescription()) : null)
                .publishedAt(published ? e.getPublishedAt() : null)
                .lockVersion(e.getLockVersion()).createdAt(e.getCreatedAt()).updatedAt(e.getUpdatedAt()).build();
    }
}

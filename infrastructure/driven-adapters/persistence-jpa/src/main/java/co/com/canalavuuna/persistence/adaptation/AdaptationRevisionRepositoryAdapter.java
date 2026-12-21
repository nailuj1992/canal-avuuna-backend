package co.com.canalavuuna.persistence.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.RevisionOrigin;
import co.com.canalavuuna.model.adaptation.RevisionStatus;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationRevisionRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AdaptationRevisionRepositoryAdapter implements AdaptationRevisionRepository {

    private final AdaptationRevisionJpaRepository jpa;
    private final ChapterAdaptationJpaRepository adaptations;

    public AdaptationRevisionRepositoryAdapter(AdaptationRevisionJpaRepository jpa,
                                               ChapterAdaptationJpaRepository adaptations) {
        this.jpa = jpa;
        this.adaptations = adaptations;
    }

    /** Bloquea la adaptacion para numerar: dos versiones simultaneas nunca reciben el mismo numero. */
    @Override
    @Transactional
    public AdaptationRevision insert(AdaptationRevision r) {
        adaptations.lock(r.getAdaptationId()).orElseThrow(AdaptationException::notFound);
        AdaptationRevisionEntity e = new AdaptationRevisionEntity();
        e.setId(r.getId());
        e.setAdaptationId(r.getAdaptationId());
        e.setNumber(jpa.maxNumber(r.getAdaptationId()) + 1);
        e.setSourceVersion(r.getSourceVersion());
        e.setSourceTitle(r.getSourceTitle());
        e.setSourceContent(r.getSourceContent());
        e.setTitle(r.getTitle());
        e.setContent(r.getContent());
        e.setWordCount(r.getWordCount());
        e.setOrigin(r.getOrigin().name());
        e.setStatus(r.getStatus().name());
        e.setGenerationId(r.getGenerationId());
        e.setBaseRevisionId(r.getBaseRevisionId());
        e.setEditVersion(r.getEditVersion());
        e.setCreatedAt(r.getCreatedAt());
        e.setUpdatedAt(r.getUpdatedAt());
        e.setReviewedAt(r.getReviewedAt());
        return toDomain(jpa.saveAndFlush(e));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AdaptationRevision> findById(UUID id) {
        return jpa.findById(id).map(AdaptationRevisionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> findTitles(Collection<UUID> ids) {
        Map<UUID, String> titles = new HashMap<>();
        if (!ids.isEmpty()) {
            jpa.findTitles(ids).forEach(row -> titles.put((UUID) row[0], (String) row[1]));
        }
        return titles;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdaptationRevision> findByAdaptation(UUID adaptationId) {
        return jpa.findByAdaptationIdOrderByNumberDesc(adaptationId).stream()
                .map(AdaptationRevisionRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdaptationRevision> findPending(UUID adaptationId) {
        return jpa.findByAdaptationIdAndStatusOrderByNumberDesc(adaptationId, RevisionStatus.PROPOSED.name())
                .stream().map(AdaptationRevisionRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional
    public boolean saveEdit(AdaptationRevision r, int expectedEditVersion) {
        return jpa.updateText(r.getId(), expectedEditVersion, r.getTitle(), r.getContent(), r.getWordCount(),
                r.getEditVersion(), r.getUpdatedAt()) == 1;
    }

    @Override
    @Transactional
    public boolean saveDiscard(AdaptationRevision r, int expectedEditVersion) {
        return jpa.review(r.getId(), expectedEditVersion, RevisionStatus.DISCARDED.name(), r.getReviewedAt()) == 1;
    }

    static AdaptationRevision toDomain(AdaptationRevisionEntity e) {
        return AdaptationRevision.builder().id(e.getId()).adaptationId(e.getAdaptationId()).number(e.getNumber())
                .sourceVersion(e.getSourceVersion()).sourceTitle(e.getSourceTitle())
                .sourceContent(e.getSourceContent()).title(e.getTitle()).content(e.getContent())
                .wordCount(e.getWordCount()).origin(RevisionOrigin.valueOf(e.getOrigin()))
                .status(RevisionStatus.valueOf(e.getStatus())).generationId(e.getGenerationId())
                .baseRevisionId(e.getBaseRevisionId()).editVersion(e.getEditVersion()).createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt()).reviewedAt(e.getReviewedAt()).build();
    }
}

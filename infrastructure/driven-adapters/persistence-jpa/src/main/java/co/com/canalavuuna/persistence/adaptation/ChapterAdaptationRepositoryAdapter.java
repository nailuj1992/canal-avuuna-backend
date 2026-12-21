package co.com.canalavuuna.persistence.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;
import co.com.canalavuuna.model.adaptation.RevisionStatus;
import co.com.canalavuuna.model.adaptation.gateways.ChapterAdaptationRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class ChapterAdaptationRepositoryAdapter implements ChapterAdaptationRepository {

    private final ChapterAdaptationJpaRepository jpa;
    private final AdaptationRevisionJpaRepository revisions;

    public ChapterAdaptationRepositoryAdapter(ChapterAdaptationJpaRepository jpa,
                                              AdaptationRevisionJpaRepository revisions) {
        this.jpa = jpa;
        this.revisions = revisions;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ChapterAdaptation> findById(UUID id) {
        return jpa.findById(id).map(ChapterAdaptationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChapterAdaptation> findByIds(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jpa.findAllById(ids).stream().map(ChapterAdaptationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ChapterAdaptation> findByChapterAndLocale(UUID chapterId, String targetLocale) {
        return jpa.findByChapterIdAndTargetLocale(chapterId, targetLocale)
                .map(ChapterAdaptationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChapterAdaptation> findByChapter(UUID chapterId) {
        return jpa.findByChapterIdOrderByTargetLocale(chapterId).stream()
                .map(ChapterAdaptationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChapterAdaptation> findByChapters(Collection<UUID> chapterIds, String targetLocale) {
        if (chapterIds.isEmpty()) {
            return List.of();
        }
        return jpa.findByChapterIdInAndTargetLocale(chapterIds, targetLocale).stream()
                .map(ChapterAdaptationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional
    public ChapterAdaptation createIfAbsent(ChapterAdaptation a) {
        jpa.insertIfAbsent(a.getId(), a.getChapterId(), a.getTargetLocale(), a.getCreatedAt());
        return jpa.findByChapterIdAndTargetLocale(a.getChapterId(), a.getTargetLocale())
                .map(ChapterAdaptationRepositoryAdapter::toDomain).orElseThrow();
    }

    /** Atomico: si la adaptacion o la version cambiaron, se deshace la transaccion y no queda nada a medias. */
    @Override
    @Transactional
    public boolean approve(ChapterAdaptation a, int expectedLock, AdaptationRevision r, int expectedEditVersion) {
        boolean ok = jpa.updateCurrent(a.getId(), expectedLock, a.getCurrentRevisionId(), a.getLockVersion(),
                a.getUpdatedAt()) == 1
                && revisions.review(r.getId(), expectedEditVersion, RevisionStatus.APPROVED.name(),
                r.getReviewedAt()) == 1;
        if (!ok) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return false;
        }
        revisions.supersede(a.getId(), r.getId(), r.getSourceVersion(), r.getReviewedAt());
        return true;
    }

    @Override
    @Transactional
    public boolean savePublication(ChapterAdaptation a, int expectedLock) {
        return jpa.updatePublication(a.getId(), expectedLock, a.getPublishedRevisionId(), a.getPublishedAt(),
                a.getLockVersion(), a.getUpdatedAt()) == 1;
    }

    static ChapterAdaptation toDomain(ChapterAdaptationEntity e) {
        return ChapterAdaptation.builder().id(e.getId()).chapterId(e.getChapterId()).targetLocale(e.getTargetLocale())
                .currentRevisionId(e.getCurrentRevisionId()).publishedRevisionId(e.getPublishedRevisionId())
                .publishedAt(e.getPublishedAt()).lockVersion(e.getLockVersion()).createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt()).build();
    }
}

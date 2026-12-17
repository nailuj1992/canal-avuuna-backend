package co.com.canalavuuna.persistence.story;

import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class ChapterRepositoryAdapter implements ChapterRepository {

    private final ChapterJpaRepository jpa;

    public ChapterRepositoryAdapter(ChapterJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChapterSummary> findAllSummaries() {
        return jpa.findAllSummaries();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChapterSummary> findSummariesByBook(UUID bookId) {
        return jpa.findSummariesByBook(bookId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Chapter> findAll() {
        return jpa.findAllByOrderByBookIdAscPositionAscCreatedAtAsc().stream()
                .map(ChapterRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Chapter> findByBook(UUID bookId) {
        return jpa.findByBookIdOrderByPositionAscCreatedAtAsc(bookId).stream()
                .map(ChapterRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Chapter> findById(UUID id) {
        return jpa.findById(id).map(ChapterRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Chapter> findByBookAndSlug(UUID bookId, String slug) {
        return jpa.findByBookIdAndSlug(bookId, slug).map(ChapterRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public Chapter save(Chapter chapter) {
        ChapterEntity entity = jpa.findById(chapter.getId()).orElseGet(ChapterEntity::new);
        entity.setId(chapter.getId());
        entity.setBookId(chapter.getBookId());
        entity.setTitle(chapter.getTitle());
        entity.setSlug(chapter.getSlug());
        entity.setContent(chapter.getContent());
        entity.setWordCount(chapter.getWordCount());
        entity.setPosition(chapter.getPosition());
        entity.setPublishAt(chapter.getPublishAt());
        entity.setVersion(chapter.getVersion());
        entity.setCreatedAt(chapter.getCreatedAt());
        entity.setUpdatedAt(chapter.getUpdatedAt());
        return toDomain(jpa.save(entity));
    }

    @Override
    @Transactional
    public boolean saveText(Chapter c, int expectedVersion) {
        return jpa.updateText(c.getId(), expectedVersion, c.getTitle(), c.getSlug(), c.getContent(), c.getWordCount(),
                c.getVersion(), c.getUpdatedAt()) > 0;
    }

    @Override
    @Transactional
    public boolean savePublication(Chapter c, Instant previousPublishAt) {
        if (c.getPublishAt() == null) {
            return previousPublishAt == null ? jpa.keepDraft(c.getId(), c.getUpdatedAt()) > 0
                    : jpa.unpublish(c.getId(), previousPublishAt, c.getUpdatedAt()) > 0;
        }
        return previousPublishAt == null ? jpa.publishDraft(c.getId(), c.getPublishAt(), c.getUpdatedAt()) > 0
                : jpa.updatePublication(c.getId(), previousPublishAt, c.getPublishAt(), c.getUpdatedAt()) > 0;
    }

    /** Solo posicion y fecha de cambio: un reordenamiento nunca pisa un texto guardado mientras tanto. */
    @Override
    @Transactional
    public void savePositions(List<Chapter> chapters) {
        chapters.forEach(c -> jpa.updatePosition(c.getId(), c.getPosition(), c.getUpdatedAt()));
    }

    @Override
    @Transactional
    public void deleteById(UUID id) {
        jpa.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChapterSummary> findUnannounced(Instant now, int limit) {
        return jpa.findUnannounced(now, PageRequest.of(0, limit));
    }

    @Override
    @Transactional
    public void markAnnounced(UUID id, Instant announcedAt) {
        jpa.markAnnounced(id, announcedAt);
    }

    static Chapter toDomain(ChapterEntity e) {
        return Chapter.builder().id(e.getId()).bookId(e.getBookId()).title(e.getTitle()).slug(e.getSlug())
                .content(e.getContent()).wordCount(e.getWordCount()).position(e.getPosition())
                .publishAt(e.getPublishAt()).version(e.getVersion()).createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt()).build();
    }
}

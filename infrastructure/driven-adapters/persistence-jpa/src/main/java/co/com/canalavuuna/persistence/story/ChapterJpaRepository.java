package co.com.canalavuuna.persistence.story;

import co.com.canalavuuna.model.story.ChapterSummary;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChapterJpaRepository extends JpaRepository<ChapterEntity, UUID> {

    String SUMMARY = "select new co.com.canalavuuna.model.story.ChapterSummary(c.id, c.bookId, c.title, c.slug, "
            + "c.wordCount, c.position, c.publishAt, c.updatedAt) from ChapterEntity c ";

    /** Sin la columna content: las listas no cargan el texto de cada capitulo. */
    @Query(SUMMARY + "order by c.bookId, c.position, c.createdAt")
    List<ChapterSummary> findAllSummaries();

    @Query(SUMMARY + "where c.bookId = :bookId order by c.position, c.createdAt")
    List<ChapterSummary> findSummariesByBook(@Param("bookId") UUID bookId);

    List<ChapterEntity> findAllByOrderByBookIdAscPositionAscCreatedAtAsc();

    List<ChapterEntity> findByBookIdOrderByPositionAscCreatedAtAsc(UUID bookId);

    Optional<ChapterEntity> findByBookIdAndSlug(UUID bookId, String slug);

    @Query(SUMMARY + "where c.publishAt <= :now and c.announcedAt is null order by c.publishAt, c.position, c.createdAt")
    List<ChapterSummary> findUnannounced(@Param("now") Instant now, Pageable page);

    @Modifying
    @Query("update ChapterEntity c set c.announcedAt = :announcedAt where c.id = :id")
    int markAnnounced(@Param("id") UUID id, @Param("announcedAt") Instant announcedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ChapterEntity c set c.title = :title, c.slug = :slug, c.content = :content, "
            + "c.wordCount = :wordCount, c.version = :version, c.updatedAt = :updatedAt "
            + "where c.id = :id and c.version = :expectedVersion and (c.publishAt is null or :wordCount > 0)")
    int updateText(@Param("id") UUID id, @Param("expectedVersion") int expectedVersion, @Param("title") String title,
                   @Param("slug") String slug, @Param("content") String content, @Param("wordCount") int wordCount,
                   @Param("version") int version, @Param("updatedAt") Instant updatedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ChapterEntity c set c.publishAt = :publishAt, c.updatedAt = :updatedAt "
            + "where c.id = :id and c.publishAt = :previous and c.wordCount > 0")
    int updatePublication(@Param("id") UUID id, @Param("previous") Instant previous,
                          @Param("publishAt") Instant publishAt, @Param("updatedAt") Instant updatedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ChapterEntity c set c.publishAt = :publishAt, c.updatedAt = :updatedAt "
            + "where c.id = :id and c.publishAt is null and c.wordCount > 0")
    int publishDraft(@Param("id") UUID id, @Param("publishAt") Instant publishAt,
                     @Param("updatedAt") Instant updatedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ChapterEntity c set c.updatedAt = :updatedAt where c.id = :id and c.publishAt is null")
    int keepDraft(@Param("id") UUID id, @Param("updatedAt") Instant updatedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ChapterEntity c set c.publishAt = null, c.updatedAt = :updatedAt "
            + "where c.id = :id and c.publishAt = :previous")
    int unpublish(@Param("id") UUID id, @Param("previous") Instant previous, @Param("updatedAt") Instant updatedAt);

    @Modifying
    @Query("update ChapterEntity c set c.position = :position, c.updatedAt = :updatedAt where c.id = :id")
    int updatePosition(@Param("id") UUID id, @Param("position") int position, @Param("updatedAt") Instant updatedAt);
}

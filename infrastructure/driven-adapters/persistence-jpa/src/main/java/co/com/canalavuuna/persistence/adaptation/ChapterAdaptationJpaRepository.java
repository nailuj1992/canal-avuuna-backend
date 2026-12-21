package co.com.canalavuuna.persistence.adaptation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChapterAdaptationJpaRepository extends JpaRepository<ChapterAdaptationEntity, UUID> {

    Optional<ChapterAdaptationEntity> findByChapterIdAndTargetLocale(UUID chapterId, String targetLocale);

    List<ChapterAdaptationEntity> findByChapterIdOrderByTargetLocale(UUID chapterId);

    List<ChapterAdaptationEntity> findByChapterIdInAndTargetLocale(Collection<UUID> chapterIds, String targetLocale);

    /** Crea si no existe (dos peticiones simultaneas: la segunda no falla, no inserta nada). */
    @Modifying
    @Query(value = "INSERT INTO adaptation.chapter_adaptation (id, chapter_id, target_locale, lock_version, "
            + "created_at, updated_at) VALUES (:id, :chapterId, :locale, 0, :now, :now) "
            + "ON CONFLICT (chapter_id, target_locale) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("chapterId") UUID chapterId, @Param("locale") String locale,
                       @Param("now") Instant now);

    /** Bloquea la fila (numerar versiones de una adaptacion de una en una). */
    @Query(value = "SELECT id FROM adaptation.chapter_adaptation WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<UUID> lock(@Param("id") UUID id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ChapterAdaptationEntity a set a.currentRevisionId = :revisionId, a.lockVersion = :lockVersion, "
            + "a.updatedAt = :updatedAt where a.id = :id and a.lockVersion = :expected")
    int updateCurrent(@Param("id") UUID id, @Param("expected") int expected, @Param("revisionId") UUID revisionId,
                      @Param("lockVersion") int lockVersion, @Param("updatedAt") Instant updatedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ChapterAdaptationEntity a set a.publishedRevisionId = :revisionId, a.publishedAt = :publishedAt, "
            + "a.lockVersion = :lockVersion, a.updatedAt = :updatedAt where a.id = :id and a.lockVersion = :expected")
    int updatePublication(@Param("id") UUID id, @Param("expected") int expected, @Param("revisionId") UUID revisionId,
                          @Param("publishedAt") Instant publishedAt, @Param("lockVersion") int lockVersion,
                          @Param("updatedAt") Instant updatedAt);
}

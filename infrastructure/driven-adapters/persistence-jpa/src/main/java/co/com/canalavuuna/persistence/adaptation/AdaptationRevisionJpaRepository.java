package co.com.canalavuuna.persistence.adaptation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AdaptationRevisionJpaRepository extends JpaRepository<AdaptationRevisionEntity, UUID> {

    List<AdaptationRevisionEntity> findByAdaptationIdOrderByNumberDesc(UUID adaptationId);

    List<AdaptationRevisionEntity> findByAdaptationIdAndStatusOrderByNumberDesc(UUID adaptationId, String status);

    /** Id y titulo de esas versiones (sin cargar los textos). */
    @Query("select r.id, r.title from AdaptationRevisionEntity r where r.id in :ids")
    List<Object[]> findTitles(@Param("ids") Collection<UUID> ids);

    @Query("select coalesce(max(r.number), 0) from AdaptationRevisionEntity r where r.adaptationId = :adaptationId")
    int maxNumber(@Param("adaptationId") UUID adaptationId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AdaptationRevisionEntity r set r.title = :title, r.content = :content, r.wordCount = :wordCount, "
            + "r.editVersion = :editVersion, r.updatedAt = :updatedAt "
            + "where r.id = :id and r.status = 'PROPOSED' and r.editVersion = :expected")
    int updateText(@Param("id") UUID id, @Param("expected") int expected, @Param("title") String title,
                   @Param("content") String content, @Param("wordCount") int wordCount,
                   @Param("editVersion") int editVersion, @Param("updatedAt") Instant updatedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AdaptationRevisionEntity r set r.status = :status, r.reviewedAt = :at, r.updatedAt = :at "
            + "where r.id = :id and r.status = 'PROPOSED' and r.editVersion = :expected")
    int review(@Param("id") UUID id, @Param("expected") int expected, @Param("status") String status,
               @Param("at") Instant at);

    /** Las demas propuestas basadas en un original igual o anterior a la aprobada quedan reemplazadas. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AdaptationRevisionEntity r set r.status = 'SUPERSEDED', r.updatedAt = :at "
            + "where r.adaptationId = :adaptationId and r.status = 'PROPOSED' and r.id <> :approvedId "
            + "and r.sourceVersion <= :sourceVersion")
    int supersede(@Param("adaptationId") UUID adaptationId, @Param("approvedId") UUID approvedId,
                  @Param("sourceVersion") int sourceVersion, @Param("at") Instant at);
}

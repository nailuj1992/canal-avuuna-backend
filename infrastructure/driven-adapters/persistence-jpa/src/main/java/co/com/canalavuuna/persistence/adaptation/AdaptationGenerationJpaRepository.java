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

public interface AdaptationGenerationJpaRepository extends JpaRepository<AdaptationGenerationEntity, UUID> {

    Optional<AdaptationGenerationEntity> findFirstByAdaptationIdOrderByCreatedAtDesc(UUID adaptationId);

    List<AdaptationGenerationEntity> findByAdaptationIdOrderByCreatedAtDesc(UUID adaptationId);

    List<AdaptationGenerationEntity> findByAdaptationIdIn(Collection<UUID> adaptationIds);

    List<AdaptationGenerationEntity> findByStatusOrderByCreatedAt(String status);

    Optional<AdaptationGenerationEntity> findFirstByAdaptationIdAndStatusIn(UUID adaptationId,
                                                                           Collection<String> statuses);

    long countByCreatedAtAfter(Instant since);

    List<AdaptationGenerationEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(
            Instant from, Instant to);

    /**
     * En cola, salvo que la adaptacion ya tenga una activa: el indice unico parcial uq_generation_active lo impide y
     * ON CONFLICT lo convierte en "no inserta" en vez de un error.
     */
    @Modifying
    @Query(value = "INSERT INTO adaptation.generation (id, adaptation_id, source_version, base_revision_id, "
            + "reuse_unchanged, provider, model, prompt_version, status, created_at) VALUES (:id, :adaptationId, "
            + ":sourceVersion, :baseRevisionId, :reuse, :provider, :model, :promptVersion, 'QUEUED', :createdAt) "
            + "ON CONFLICT DO NOTHING", nativeQuery = true)
    int insertQueued(@Param("id") UUID id, @Param("adaptationId") UUID adaptationId,
                     @Param("sourceVersion") int sourceVersion, @Param("baseRevisionId") UUID baseRevisionId,
                     @Param("reuse") boolean reuse, @Param("provider") String provider, @Param("model") String model,
                     @Param("promptVersion") String promptVersion, @Param("createdAt") Instant createdAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AdaptationGenerationEntity g set g.status = 'RUNNING', g.sourceVersion = :sourceVersion, "
            + "g.sourceWords = :sourceWords, g.segmentsTotal = :total, g.segmentsDone = :done, "
            + "g.segmentsReused = :reused, g.startedAt = :startedAt where g.id = :id and g.status = 'QUEUED'")
    int claim(@Param("id") UUID id, @Param("sourceVersion") int sourceVersion, @Param("sourceWords") int sourceWords,
              @Param("total") int total, @Param("done") int done, @Param("reused") int reused,
              @Param("startedAt") Instant startedAt);
}

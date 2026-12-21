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

public interface MetadataAdaptationJpaRepository extends JpaRepository<MetadataAdaptationEntity, UUID> {

    Optional<MetadataAdaptationEntity> findByEntityTypeAndEntityIdAndTargetLocale(String entityType, UUID entityId,
                                                                                  String targetLocale);

    List<MetadataAdaptationEntity> findByEntityTypeAndEntityIdInAndTargetLocale(String entityType,
                                                                                Collection<UUID> entityIds,
                                                                                String targetLocale);

    /** Crea si no existe (dos peticiones simultaneas: la segunda no falla, no inserta nada). */
    @Modifying
    @Query(value = "INSERT INTO adaptation.metadata_adaptation (id, entity_type, entity_id, target_locale, "
            + "lock_version, created_at, updated_at) VALUES (:id, :type, :entityId, :locale, 0, :now, :now) "
            + "ON CONFLICT (entity_type, entity_id, target_locale) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("type") String type, @Param("entityId") UUID entityId,
                       @Param("locale") String locale, @Param("now") Instant now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update MetadataAdaptationEntity m set "
            + "m.proposedSourceTitle = :#{#e.proposedSourceTitle}, "
            + "m.proposedSourceDescription = :#{#e.proposedSourceDescription}, "
            + "m.proposedTitle = :#{#e.proposedTitle}, m.proposedDescription = :#{#e.proposedDescription}, "
            + "m.proposedOrigin = :#{#e.proposedOrigin}, m.proposedAt = :#{#e.proposedAt}, "
            + "m.publishedSourceTitle = :#{#e.publishedSourceTitle}, "
            + "m.publishedSourceDescription = :#{#e.publishedSourceDescription}, "
            + "m.publishedTitle = :#{#e.publishedTitle}, m.publishedDescription = :#{#e.publishedDescription}, "
            + "m.publishedAt = :#{#e.publishedAt}, m.lockVersion = :#{#e.lockVersion}, "
            + "m.updatedAt = :#{#e.updatedAt} where m.id = :#{#e.id} and m.lockVersion = :expected")
    int updateIfLock(@Param("e") MetadataAdaptationEntity e, @Param("expected") int expected);
}

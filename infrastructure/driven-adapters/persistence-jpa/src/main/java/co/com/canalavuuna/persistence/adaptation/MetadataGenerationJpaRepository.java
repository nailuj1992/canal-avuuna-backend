package co.com.canalavuuna.persistence.adaptation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MetadataGenerationJpaRepository extends JpaRepository<MetadataGenerationEntity, UUID> {

    long countByCreatedAtAfter(Instant since);

    List<MetadataGenerationEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(
            Instant from, Instant to);

    List<MetadataGenerationEntity> findByMetadataAdaptationIdInOrderByCreatedAtDesc(Collection<UUID> ids);
}

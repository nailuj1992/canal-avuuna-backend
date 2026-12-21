package co.com.canalavuuna.persistence.adaptation;

import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.MetadataGeneration;
import co.com.canalavuuna.model.adaptation.gateways.MetadataGenerationRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public class MetadataGenerationRepositoryAdapter implements MetadataGenerationRepository {

    private final MetadataGenerationJpaRepository jpa;

    public MetadataGenerationRepositoryAdapter(MetadataGenerationJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public void insert(MetadataGeneration g) {
        MetadataGenerationEntity e = new MetadataGenerationEntity();
        e.setId(g.id());
        e.setMetadataAdaptationId(g.metadataAdaptationId());
        e.setProvider(g.provider());
        e.setModel(g.model());
        e.setPromptVersion(g.promptVersion());
        e.setStatus(g.status().name());
        e.setAttempts(g.attempts());
        e.setInputTokens(g.inputTokens());
        e.setOutputTokens(g.outputTokens());
        e.setEstimatedCost(g.estimatedCost());
        e.setErrorMessage(g.errorMessage());
        e.setCreatedAt(g.createdAt());
        jpa.save(e);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MetadataGeneration> findByAdaptations(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jpa.findByMetadataAdaptationIdInOrderByCreatedAtDesc(ids).stream()
                .map(MetadataGenerationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MetadataGeneration> findCreatedBetween(Instant from, Instant to) {
        return jpa.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(from, to).stream()
                .map(MetadataGenerationRepositoryAdapter::toDomain).toList();
    }

    static MetadataGeneration toDomain(MetadataGenerationEntity e) {
        return new MetadataGeneration(e.getId(), e.getMetadataAdaptationId(), e.getProvider(), e.getModel(),
                e.getPromptVersion(), GenerationStatus.valueOf(e.getStatus()), e.getAttempts(), e.getInputTokens(),
                e.getOutputTokens(), e.getEstimatedCost(), e.getErrorMessage(), e.getCreatedAt());
    }
}

package co.com.canalavuuna.persistence.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationGenerationRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AdaptationGenerationRepositoryAdapter implements AdaptationGenerationRepository {

    private static final List<String> ACTIVE = List.of(GenerationStatus.QUEUED.name(), GenerationStatus.RUNNING.name());

    private final AdaptationGenerationJpaRepository jpa;
    private final MetadataGenerationJpaRepository metadataJpa;

    public AdaptationGenerationRepositoryAdapter(AdaptationGenerationJpaRepository jpa,
                                                 MetadataGenerationJpaRepository metadataJpa) {
        this.jpa = jpa;
        this.metadataJpa = metadataJpa;
    }

    @Override
    @Transactional
    public AdaptationGeneration enqueue(AdaptationGeneration g) {
        int inserted = jpa.insertQueued(g.getId(), g.getAdaptationId(), g.getSourceVersion(), g.getBaseRevisionId(),
                g.isReuseUnchanged(), g.getProvider(), g.getModel(), g.getPromptVersion(), g.getCreatedAt());
        if (inserted == 1) {
            return jpa.findById(g.getId()).map(AdaptationGenerationRepositoryAdapter::toDomain).orElseThrow();
        }
        return jpa.findFirstByAdaptationIdAndStatusIn(g.getAdaptationId(), ACTIVE)
                .map(AdaptationGenerationRepositoryAdapter::toDomain)
                .orElseThrow(() -> new IllegalStateException("generation not queued"));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AdaptationGeneration> findById(UUID id) {
        return jpa.findById(id).map(AdaptationGenerationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AdaptationGeneration> findLatest(UUID adaptationId) {
        return jpa.findFirstByAdaptationIdOrderByCreatedAtDesc(adaptationId)
                .map(AdaptationGenerationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdaptationGeneration> findByAdaptation(UUID adaptationId) {
        return jpa.findByAdaptationIdOrderByCreatedAtDesc(adaptationId).stream()
                .map(AdaptationGenerationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdaptationGeneration> findCreatedBetween(Instant from, Instant to) {
        return jpa.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(from, to).stream()
                .map(AdaptationGenerationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdaptationGeneration> findByAdaptations(Collection<UUID> adaptationIds) {
        if (adaptationIds.isEmpty()) {
            return List.of();
        }
        return jpa.findByAdaptationIdIn(adaptationIds).stream()
                .map(AdaptationGenerationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdaptationGeneration> findByStatus(GenerationStatus status) {
        return jpa.findByStatusOrderByCreatedAt(status.name()).stream()
                .map(AdaptationGenerationRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional
    public boolean claim(AdaptationGeneration g) {
        return jpa.claim(g.getId(), g.getSourceVersion(), g.getSourceWords(), g.getSegmentsTotal(),
                g.getSegmentsDone(), g.getSegmentsReused(), g.getStartedAt()) == 1;
    }

    @Override
    @Transactional
    public void save(AdaptationGeneration g) {
        jpa.findById(g.getId()).ifPresent(e -> {
            e.setSourceVersion(g.getSourceVersion());
            e.setModel(g.getModel());
            e.setStatus(g.getStatus().name());
            e.setAttempts(g.getAttempts());
            e.setSegmentsTotal(g.getSegmentsTotal());
            e.setSegmentsDone(g.getSegmentsDone());
            e.setSegmentsReused(g.getSegmentsReused());
            e.setSourceWords(g.getSourceWords());
            e.setInputTokens(g.getInputTokens());
            e.setOutputTokens(g.getOutputTokens());
            e.setEstimatedCost(g.getEstimatedCost());
            e.setRevisionId(g.getRevisionId());
            e.setErrorMessage(g.getErrorMessage());
            e.setStartedAt(g.getStartedAt());
            e.setCompletedAt(g.getCompletedAt());
            jpa.save(e);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public long countCreatedSince(Instant since) {
        // Capitulos y titulos de relatos y libros comparten el limite diario.
        return jpa.countByCreatedAtAfter(since) + metadataJpa.countByCreatedAtAfter(since);
    }

    static AdaptationGeneration toDomain(AdaptationGenerationEntity e) {
        return AdaptationGeneration.builder().id(e.getId()).adaptationId(e.getAdaptationId())
                .sourceVersion(e.getSourceVersion()).baseRevisionId(e.getBaseRevisionId())
                .reuseUnchanged(e.isReuseUnchanged()).provider(e.getProvider()).model(e.getModel())
                .promptVersion(e.getPromptVersion()).status(GenerationStatus.valueOf(e.getStatus()))
                .attempts(e.getAttempts()).segmentsTotal(e.getSegmentsTotal()).segmentsDone(e.getSegmentsDone())
                .segmentsReused(e.getSegmentsReused()).sourceWords(e.getSourceWords())
                .inputTokens(e.getInputTokens()).outputTokens(e.getOutputTokens())
                .estimatedCost(e.getEstimatedCost()).revisionId(e.getRevisionId())
                .errorMessage(e.getErrorMessage()).createdAt(e.getCreatedAt()).startedAt(e.getStartedAt())
                .completedAt(e.getCompletedAt()).build();
    }
}

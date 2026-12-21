package co.com.canalavuuna.api.rest.adaptation.dto;

import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.GenerationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Intento de generacion: estado, progreso, procedencia (proveedor, modelo, instrucciones) y consumo. */
public record GenerationResponse(UUID id, UUID adaptationId, GenerationStatus status, int sourceVersion,
                                 String provider, String model, String promptVersion, boolean reuseUnchanged,
                                 int attempts, int segmentsTotal, int segmentsDone, int segmentsReused,
                                 int sourceWords, int inputTokens, int outputTokens, BigDecimal estimatedCost,
                                 UUID revisionId, String errorMessage, Instant createdAt, Instant startedAt,
                                 Instant completedAt) {

    public static GenerationResponse from(AdaptationGeneration g) {
        return g == null ? null : new GenerationResponse(g.getId(), g.getAdaptationId(), g.getStatus(),
                g.getSourceVersion(), g.getProvider(), g.getModel(), g.getPromptVersion(), g.isReuseUnchanged(),
                g.getAttempts(), g.getSegmentsTotal(), g.getSegmentsDone(), g.getSegmentsReused(), g.getSourceWords(),
                g.getInputTokens(), g.getOutputTokens(), g.getEstimatedCost(), g.getRevisionId(), g.getErrorMessage(),
                g.getCreatedAt(), g.getStartedAt(), g.getCompletedAt());
    }
}

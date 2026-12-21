package co.com.canalavuuna.model.adaptation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Una generacion con IA del titulo y la descripcion de un relato o libro: modelo que respondio, tokens y coste
 * estimado (para el presupuesto), o el error. Cuenta para el limite diario de generaciones.
 */
public record MetadataGeneration(UUID id, UUID metadataAdaptationId, String provider, String model,
                                 String promptVersion, GenerationStatus status, int attempts, int inputTokens,
                                 int outputTokens, BigDecimal estimatedCost, String errorMessage, Instant createdAt) {

    public MetadataGeneration {
        estimatedCost = estimatedCost == null ? BigDecimal.ZERO : estimatedCost;
        if (errorMessage != null && errorMessage.length() > AdaptationGeneration.MAX_ERROR) {
            errorMessage = errorMessage.substring(0, AdaptationGeneration.MAX_ERROR);
        }
        if (model != null && model.length() > 80) {
            model = model.substring(0, 80);
        }
    }
}

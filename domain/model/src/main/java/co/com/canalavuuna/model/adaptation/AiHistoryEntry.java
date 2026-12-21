package co.com.canalavuuna.model.adaptation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Una generacion con IA en el historial: que se tradujo (capitulo, relato o libro), con que modelo, cuantas llamadas
 * (intentos), tokens y coste, y el error si fallo. Titulos y nombres son los actuales (null si ya no existe).
 *
 * @param kind       CHAPTER, STORY o BOOK
 * @param entityId   id del capitulo, relato o libro
 * @param storyId    relato al que pertenece (para enlazar al panel)
 * @param segments   bloques enviados (capitulos; 1 en titulos)
 * @param sourceWords palabras del original procesadas (capitulos; 0 en titulos)
 */
public record AiHistoryEntry(UUID id, Instant createdAt, String kind, UUID entityId, UUID storyId, String storyTitle,
                             String title, String targetLocale, GenerationStatus status, String provider,
                             String model, String promptVersion, int attempts, int segments, int sourceWords,
                             int inputTokens, int outputTokens, BigDecimal estimatedCost, String errorMessage) {
}

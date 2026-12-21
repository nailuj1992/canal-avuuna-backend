package co.com.canalavuuna.model.adaptation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Historial de generaciones con IA de un periodo (capitulos y titulos), de la mas nueva a la mas antigua, con los
 * totales de todo lo filtrado. {@code truncated}: hay mas generaciones que las devueltas (los totales las incluyen).
 */
public record AiHistory(Instant from, Instant to, List<AiHistoryEntry> entries, boolean truncated, int generations,
                        int succeeded, int failed, long inputTokens, long outputTokens, BigDecimal estimatedCost,
                        List<String> models) {

    public AiHistory {
        entries = List.copyOf(entries);
        models = List.copyOf(models);
    }
}

package co.com.canalavuuna.model.adaptation;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;

/**
 * Limites y costes de la generacion ({@code app.adaptation.*}).
 *
 * @param maxGenerationsPerDay  generaciones como mucho en 24 h (todas las adaptaciones): tope de gasto
 * @param maxSourceCharacters   texto plano maximo de un capitulo a adaptar
 * @param chunkCharacters       tamaño objetivo de cada bloque enviado a la IA (se corta entre escenas o parrafos)
 * @param maxAttempts           intentos por bloque ante errores transitorios o respuestas invalidas
 * @param retryBackoff          espera antes del primer reintento (se duplica en cada uno)
 * @param maxOutputTokens       tope de tokens de salida por llamada
 * @param inputPricePerMillion  USD por millon de tokens de entrada (estimacion; 0 = sin estimar)
 * @param outputPricePerMillion USD por millon de tokens de salida
 */
public record AdaptationSettings(int maxGenerationsPerDay, int maxSourceCharacters, int chunkCharacters,
                                 int maxAttempts, Duration retryBackoff, int maxOutputTokens,
                                 BigDecimal inputPricePerMillion, BigDecimal outputPricePerMillion) {

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    public AdaptationSettings {
        maxGenerationsPerDay = Math.max(0, maxGenerationsPerDay);
        maxSourceCharacters = maxSourceCharacters <= 0 ? 200_000 : maxSourceCharacters;
        chunkCharacters = Math.max(1_000, chunkCharacters);
        maxAttempts = Math.max(1, Math.min(5, maxAttempts));
        retryBackoff = retryBackoff == null || retryBackoff.isNegative() ? Duration.ofSeconds(2) : retryBackoff;
        maxOutputTokens = maxOutputTokens <= 0 ? 16_000 : maxOutputTokens;
        inputPricePerMillion = inputPricePerMillion == null ? BigDecimal.ZERO : inputPricePerMillion;
        outputPricePerMillion = outputPricePerMillion == null ? BigDecimal.ZERO : outputPricePerMillion;
    }

    public boolean pricesConfigured() {
        return inputPricePerMillion.signum() > 0 || outputPricePerMillion.signum() > 0;
    }

    public BigDecimal cost(int inputTokens, int outputTokens) {
        return inputPricePerMillion.multiply(BigDecimal.valueOf(inputTokens))
                .add(outputPricePerMillion.multiply(BigDecimal.valueOf(outputTokens)))
                .divide(MILLION, MathContext.DECIMAL64);
    }
}

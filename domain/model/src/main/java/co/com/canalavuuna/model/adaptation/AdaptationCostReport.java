package co.com.canalavuuna.model.adaptation;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Lo que costo (estimado) adaptar un relato a un idioma, por capitulo, y una proyeccion de lo que falta. La base de la
 * proyeccion son las generaciones COMPLETAS que terminaron bien (sin parrafos reutilizados): su coste y sus tokens
 * por cada 1.000 palabras del original. Sin generaciones completas, la proyeccion es null.
 *
 * @param costPerThousandWords    USD por 1.000 palabras (con los precios configurados; null sin datos)
 * @param inputTokensPerThousand  tokens de entrada por 1.000 palabras (para recalcular con otros precios)
 * @param outputTokensPerThousand tokens de salida por 1.000 palabras
 * @param pendingWords            palabras de los capitulos aun sin version aprobada
 * @param projectedCost           coste estimado de adaptar esas palabras
 * @param pricesConfigured        hay precios configurados (si no, los costes salen 0: mirar los tokens)
 */
public record AdaptationCostReport(UUID storyId, String locale, List<ChapterCost> chapters, long totalWords,
                                   int totalGenerations, long inputTokens, long outputTokens, BigDecimal totalCost,
                                   BigDecimal costPerThousandWords, Long inputTokensPerThousand,
                                   Long outputTokensPerThousand, long pendingWords, BigDecimal projectedCost,
                                   List<String> models, boolean pricesConfigured) {

    public AdaptationCostReport {
        chapters = List.copyOf(chapters);
        models = List.copyOf(models);
    }
}

package co.com.canalavuuna.model.sync;

/**
 * Umbrales del emparejamiento documento-web (configurables: {@code app.sync.matching.*}). Son conservadores: ante la
 * duda, el elemento queda en conflicto y lo decide el administrador.
 *
 * @param contentWeight        peso del parecido del texto en la puntuacion
 * @param titleWeight          peso del parecido del titulo
 * @param numberWeight         peso de que coincida el numero
 * @param matchScore           puntuacion minima para emparejar sin preguntar
 * @param matchContent         parecido minimo del texto para emparejar sin preguntar (una reescritura mayor pregunta)
 * @param margin               ventaja minima sobre el segundo mejor candidato para emparejar sin preguntar
 * @param candidateContent     parecido del texto a partir del cual un capitulo es "candidato razonable": con uno asi,
 *                             nunca se crea un capitulo nuevo sin preguntar
 * @param candidateTitle       parecido del titulo a partir del cual tambien es candidato razonable
 * @param splitContainment     fraccion de un texto contenida en otro para sospechar division o fusion
 * @param minWordsForContent   con menos palabras, el parecido del texto no es fiable (se exige titulo y numero)
 * @param largeDropRatio       avisar si el texto nuevo tiene menos de esta fraccion de las palabras actuales
 */
public record MatchingThresholds(double contentWeight, double titleWeight, double numberWeight, double matchScore,
                                 double matchContent, double margin, double candidateContent, double candidateTitle,
                                 double splitContainment, int minWordsForContent, double largeDropRatio) {

    public static final MatchingThresholds DEFAULTS = new MatchingThresholds(0.6, 0.25, 0.15, 0.65, 0.6, 0.1, 0.2,
            0.8, 0.6, 30, 0.5);

    public MatchingThresholds {
        check(contentWeight + titleWeight + numberWeight > 0, "weights");
        check(between(matchScore) && between(matchContent) && between(margin) && between(candidateContent)
                && between(candidateTitle) && between(splitContainment) && between(largeDropRatio), "ranges");
        check(candidateContent <= matchContent, "candidateContent must not exceed matchContent");
        check(minWordsForContent >= 0, "minWordsForContent");
    }

    private static boolean between(double value) {
        return value >= 0 && value <= 1;
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new IllegalArgumentException("Invalid sync matching thresholds: " + what);
        }
    }
}

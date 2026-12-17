package co.com.canalavuuna.model.sync;

/**
 * Ajustes de la deteccion de estructura (configurables: {@code app.sync.detection.*}).
 *
 * @param acceptScore      puntuacion minima de un encabezado para tomarlo como capitulo, libro, prologo o epilogo
 * @param doubtfulScore    a partir de esta puntuacion (y por debajo de {@code acceptScore}) se muestra como dudoso
 * @param maxHeadingLength un encabezado nunca es mas largo que esto
 * @param tocRun           encabezados seguidos sin texto entre ellos (antes del primer capitulo con texto) que se
 *                         toman como indice
 */
public record DetectionSettings(double acceptScore, double doubtfulScore, int maxHeadingLength, int tocRun) {

    public static final DetectionSettings DEFAULTS = new DetectionSettings(0.6, 0.35, 150, 3);

    public DetectionSettings {
        if (!(doubtfulScore >= 0 && doubtfulScore < acceptScore && acceptScore <= 1) || maxHeadingLength < 20
                || tocRun < 2) {
            throw new IllegalArgumentException("Invalid sync detection settings");
        }
    }
}

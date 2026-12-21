package co.com.canalavuuna.model.adaptation;

/**
 * Estado de una adaptacion, derivado de sus datos (no se guarda: asi nunca se desincroniza del original). Por orden de
 * prioridad: generando, pendiente de revision, fallida, sin texto, desactualizada (el original cambio despues de la
 * version vigente), publicada, aprobada. "Desactualizada" se ve aunque este publicada (ver {@code outdated}).
 */
public enum AdaptationStatus {
    DRAFT, GENERATING, PENDING_REVIEW, APPROVED, PUBLISHED, OUTDATED, FAILED;

    /**
     * @param generating        hay una generacion en cola o en curso
     * @param pendingProposals  hay propuestas sin revisar
     * @param lastFailed        la ultima generacion fallo y no dejo propuesta
     * @param current           version vigente (null: ninguna aprobada)
     * @param published         la vigente es la publicada
     * @param chapterVersion    version actual del original
     */
    public static AdaptationStatus of(boolean generating, boolean pendingProposals, boolean lastFailed,
                                      AdaptationRevision current, boolean published, int chapterVersion) {
        if (generating) {
            return GENERATING;
        }
        if (pendingProposals) {
            return PENDING_REVIEW;
        }
        if (lastFailed) {
            return FAILED;
        }
        if (current == null) {
            return DRAFT;
        }
        if (current.isBehind(chapterVersion)) {
            return OUTDATED;
        }
        return published ? PUBLISHED : APPROVED;
    }
}

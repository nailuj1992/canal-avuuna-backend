package co.com.canalavuuna.model.sync;

/** Paso de una sincronizacion. */
public enum SyncStatus {
    /** Recibiendo los bloques y las imagenes del documento. */
    UPLOADING,
    /** Analizada: se puede revisar, decidir, volver a analizar o aplicar. */
    ANALYZED,
    /** Aplicada (queda su informe). */
    APPLIED,
    /** Cancelada por el administrador (sin cambios en los relatos). */
    CANCELLED;

    public boolean isOpen() {
        return this == UPLOADING || this == ANALYZED;
    }
}

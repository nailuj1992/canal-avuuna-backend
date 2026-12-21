package co.com.canalavuuna.model.adaptation;

/** Estado de un intento de generacion: QUEUED -> RUNNING -> SUCCEEDED | FAILED (o QUEUED -> FAILED si se interrumpe). */
public enum GenerationStatus {
    QUEUED, RUNNING, SUCCEEDED, FAILED;

    public boolean active() {
        return this == QUEUED || this == RUNNING;
    }
}

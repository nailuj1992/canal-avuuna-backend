package co.com.canalavuuna.model.twitch.clip;

import java.time.Instant;

/**
 * Resultado de la ultima sincronizacion de clips, para el panel.
 *
 * @param lastRunAt     cuando termino la ultima (bien o mal).
 * @param lastSuccessAt cuando termino la ultima que salio bien; null si nunca.
 * @param lastError     por que fallo la ultima; null si salio bien.
 */
public record ClipSyncState(Instant lastRunAt, Instant lastSuccessAt, String lastError) {

    /** Tope del mensaje de error guardado. */
    public static final int MAX_ERROR = 500;

    public static ClipSyncState succeeded(Instant now) {
        return new ClipSyncState(now, now, null);
    }

    public ClipSyncState failed(String reason, Instant now) {
        String text = reason == null || reason.isBlank() ? "Unknown error" : reason.strip();
        return new ClipSyncState(now, lastSuccessAt, text.length() > MAX_ERROR ? text.substring(0, MAX_ERROR) : text);
    }
}

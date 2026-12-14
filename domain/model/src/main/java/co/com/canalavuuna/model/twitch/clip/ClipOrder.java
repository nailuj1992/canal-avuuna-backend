package co.com.canalavuuna.model.twitch.clip;

/** Orden de los clips: mas vistos primero (por defecto) o mas recientes primero. */
public enum ClipOrder {
    POPULAR, RECENT;

    /** {@code recent} (sin importar mayusculas) es RECENT; cualquier otro valor, POPULAR. */
    public static ClipOrder parse(String value) {
        return "recent".equalsIgnoreCase(value == null ? "" : value.strip()) ? RECENT : POPULAR;
    }
}

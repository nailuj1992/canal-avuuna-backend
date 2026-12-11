package co.com.canalavuuna.model.story;

/** Estado de un capitulo en un instante: se deriva de {@code publishAt}, no se guarda. */
public enum ChapterStatus {
    /** Sin fecha de publicacion: solo lo ve el administrador. */
    DRAFT,
    /** Con fecha futura: aparece solo cuando llega la hora, sin ninguna tarea programada. */
    SCHEDULED,
    /** Fecha pasada o actual: visible en el sitio. */
    PUBLISHED;

    public static ChapterStatus of(java.time.Instant publishAt, java.time.Instant now) {
        if (publishAt == null) {
            return DRAFT;
        }
        return publishAt.isAfter(now) ? SCHEDULED : PUBLISHED;
    }
}

package co.com.canalavuuna.model.youtube;

import java.time.Instant;

/**
 * Video del catalogo. {@code shortVerified} indica si {@code isShort} se confirmo con YouTube; si no (la comprobacion
 * fallo), se estimo por la duracion y se vuelve a comprobar en la siguiente sincronizacion.
 */
public record Video(String id, String title, Instant publishedAt, int durationSeconds, String thumbnailUrl,
                    Long viewCount, boolean isShort, boolean shortVerified) {

    /** Sin confirmacion de YouTube: se estima Short si dura un minuto o menos (el limite historico). */
    static final int FALLBACK_SHORT_SECONDS = 60;

    public static Video of(VideoDetails details, boolean isShort, boolean verified) {
        return new Video(details.id(), details.title(), details.publishedAt(), details.durationSeconds(),
                details.thumbnailUrl(), details.viewCount(), isShort, verified);
    }

    public static Video estimated(VideoDetails details) {
        return of(details, details.couldBeShort() && details.durationSeconds() <= FALLBACK_SHORT_SECONDS, false);
    }
}

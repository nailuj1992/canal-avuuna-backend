package co.com.canalavuuna.model.youtube;

import java.time.Instant;

/**
 * Un video tal como lo describe la API de YouTube, antes de saber si es un Short (la API no lo dice).
 * {@code viewCount} es null si el canal oculta las estadisticas.
 */
public record VideoDetails(String id, String title, Instant publishedAt, int durationSeconds, String thumbnailUrl,
                           Long viewCount) {

    /** Los Shorts duran como maximo 3 minutos; los mas largos ni se consultan. */
    public static final int SHORTS_MAX_SECONDS = 180;

    public boolean couldBeShort() {
        return durationSeconds > 0 && durationSeconds <= SHORTS_MAX_SECONDS;
    }
}

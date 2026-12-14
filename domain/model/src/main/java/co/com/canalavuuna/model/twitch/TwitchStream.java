package co.com.canalavuuna.model.twitch;

import java.time.Instant;

/**
 * El directo en curso de un canal, segun Twitch.
 *
 * @param viewerCount  espectadores en este momento; null si Twitch no lo da.
 * @param thumbnailUrl captura del directo (https de Twitch, ya con tamaño); null si no hay.
 * @param startedAt    cuando empezo; null si Twitch no lo da.
 */
public record TwitchStream(String id, String title, String gameName, Long viewerCount, String thumbnailUrl,
                           Instant startedAt) {

    public TwitchStream(String id, String title, String gameName) {
        this(id, title, gameName, null, null, null);
    }
}

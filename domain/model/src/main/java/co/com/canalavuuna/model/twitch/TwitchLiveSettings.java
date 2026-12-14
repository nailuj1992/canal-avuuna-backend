package co.com.canalavuuna.model.twitch;

import co.com.canalavuuna.model.twitch.exceptions.InvalidTwitchLiveSettingsException;

/**
 * Ajustes de los avisos de directo, desde el panel.
 *
 * @param announceDelaySeconds cuanto se espera tras empezar el directo antes de anunciarlo: Twitch tarda en listar el
 *                             directo con su titulo y categoria, y mas aun en generar la captura de la tarjeta.
 */
public record TwitchLiveSettings(int announceDelaySeconds) {

    public static final int DEFAULT_ANNOUNCE_DELAY_SECONDS = 60;
    public static final int MAX_ANNOUNCE_DELAY_SECONDS = 600;
    public static final TwitchLiveSettings DEFAULTS = new TwitchLiveSettings(DEFAULT_ANNOUNCE_DELAY_SECONDS);

    public TwitchLiveSettings {
        if (announceDelaySeconds < 0 || announceDelaySeconds > MAX_ANNOUNCE_DELAY_SECONDS) {
            throw new InvalidTwitchLiveSettingsException();
        }
    }
}

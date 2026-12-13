package co.com.canalavuuna.model.twitch;

/**
 * @param configured   hay aplicacion de Twitch (client id y secret).
 * @param subscription el canal conectado; null si no hay.
 */
public record TwitchStatus(boolean configured, TwitchSubscription subscription) {
}

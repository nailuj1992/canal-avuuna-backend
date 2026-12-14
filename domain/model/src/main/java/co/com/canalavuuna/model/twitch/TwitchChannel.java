package co.com.canalavuuna.model.twitch;

import java.time.Instant;

/**
 * El canal de Twitch del sitio: de el salen los clips. Es independiente de los avisos de directo (desconectar los
 * avisos no lo quita). Hay como mucho uno.
 */
public record TwitchChannel(String broadcasterId, String login, String displayName, Instant connectedAt) {

    public static TwitchChannel of(TwitchUser user, Instant now) {
        return new TwitchChannel(user.id(), user.login(), user.displayName(), now);
    }

    public String url() {
        return "https://www.twitch.tv/" + login;
    }
}

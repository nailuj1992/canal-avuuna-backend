package co.com.canalavuuna.model.twitch;

/**
 * Un canal de Twitch: {@code id} numerico, {@code login} en minusculas (el de la URL).
 *
 * @param profileImageUrl foto del canal (https de Twitch); null si no hay.
 */
public record TwitchUser(String id, String login, String displayName, String profileImageUrl) {

    public TwitchUser(String id, String login, String displayName) {
        this(id, login, displayName, null);
    }
}

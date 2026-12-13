package co.com.canalavuuna.model.twitch;

/** Un canal de Twitch: {@code id} numerico, {@code login} en minusculas (el de la URL). */
public record TwitchUser(String id, String login, String displayName) {
}

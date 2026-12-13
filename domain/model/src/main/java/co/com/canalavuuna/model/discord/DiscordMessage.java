package co.com.canalavuuna.model.discord;

/**
 * Un mensaje listo para Discord.
 *
 * @param content texto final (ya con la mencion al principio, si hay).
 * @param mention a quien puede notificar; {@code roleId} solo con {@link Mention#ROLE}.
 */
public record DiscordMessage(String content, Mention mention, String roleId) {
}

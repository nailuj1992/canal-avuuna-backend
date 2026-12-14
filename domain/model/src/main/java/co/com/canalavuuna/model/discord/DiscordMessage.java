package co.com.canalavuuna.model.discord;

/**
 * Un mensaje listo para Discord.
 *
 * @param content texto final (ya con la mencion al principio, si hay).
 * @param mention a quien puede notificar; {@code roleId} solo con {@link Mention#ROLE}.
 * @param card    tarjeta y boton debajo del texto; null sin tarjeta.
 */
public record DiscordMessage(String content, Mention mention, String roleId, DiscordCard card) {

    public DiscordMessage(String content, Mention mention, String roleId) {
        this(content, mention, roleId, null);
    }

    public DiscordMessage withCard(DiscordCard newCard) {
        return new DiscordMessage(content, mention, roleId, newCard);
    }
}

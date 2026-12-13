package co.com.canalavuuna.model.discord;

/**
 * @param configured hay aplicacion de Discord (se puede conectar un canal).
 * @param channel    el canal conectado, o null.
 */
public record DiscordStatus(boolean configured, DiscordChannel channel) {
}

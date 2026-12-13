package co.com.canalavuuna.model.discord;

import java.util.List;

/**
 * @param configured hay aplicacion de Discord (se pueden conectar canales).
 * @param channels   los canales conectados, uno como mucho por {@link DiscordPurpose}.
 */
public record DiscordStatus(boolean configured, List<DiscordChannel> channels) {
}

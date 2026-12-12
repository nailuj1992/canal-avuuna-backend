package co.com.canalavuuna.api.rest.discord.dto;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordStatus;

import java.time.Instant;

/** Nunca lleva el token del webhook. */
public record DiscordStatusResponse(boolean configured, boolean connected, String guildId, String channelId,
                                    String channelUrl, String webhookName, String roleId, Instant connectedAt,
                                    String lastError, Instant lastErrorAt) {

    public static DiscordStatusResponse from(DiscordStatus status) {
        DiscordChannel c = status.channel();
        if (c == null) {
            return new DiscordStatusResponse(status.configured(), false, null, null, null, null, null, null, null,
                    null);
        }
        return new DiscordStatusResponse(status.configured(), true, c.guildId(), c.channelId(), c.channelUrl(),
                c.webhookName(), c.roleId(), c.connectedAt(), c.lastError(), c.lastErrorAt());
    }
}

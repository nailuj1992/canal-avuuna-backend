package co.com.canalavuuna.api.rest.discord.dto;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.DiscordStatus;

import java.time.Instant;
import java.util.List;

/** Nunca lleva el token de los webhooks. */
public record DiscordStatusResponse(boolean configured, List<Channel> channels) {

    public record Channel(DiscordPurpose purpose, String guildId, String channelId, String channelUrl,
                          String webhookName, Instant connectedAt, String lastError, Instant lastErrorAt) {
    }

    public static DiscordStatusResponse from(DiscordStatus status) {
        return new DiscordStatusResponse(status.configured(), status.channels().stream()
                .map(DiscordStatusResponse::channel).toList());
    }

    private static Channel channel(DiscordChannel c) {
        return new Channel(c.purpose(), c.guildId(), c.channelId(), c.channelUrl(), c.webhookName(), c.connectedAt(),
                c.lastError(), c.lastErrorAt());
    }
}

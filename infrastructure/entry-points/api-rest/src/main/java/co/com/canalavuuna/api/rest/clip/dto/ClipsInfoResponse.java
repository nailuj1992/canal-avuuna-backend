package co.com.canalavuuna.api.rest.clip.dto;

import co.com.canalavuuna.model.twitch.clip.ClipsInfo;

import java.time.Instant;

public record ClipsInfoResponse(ChannelResponse channel, long clipCount, Instant lastSyncedAt) {

    public static ClipsInfoResponse from(ClipsInfo info) {
        return new ClipsInfoResponse(ChannelResponse.from(info.channel()), info.clipCount(), info.lastSyncedAt());
    }
}

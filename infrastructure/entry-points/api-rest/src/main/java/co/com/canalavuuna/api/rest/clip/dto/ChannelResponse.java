package co.com.canalavuuna.api.rest.clip.dto;

import co.com.canalavuuna.model.twitch.TwitchChannel;

import java.time.Instant;

public record ChannelResponse(String login, String displayName, String url, Instant connectedAt) {

    /** null si no hay canal. */
    public static ChannelResponse from(TwitchChannel channel) {
        return channel == null ? null
                : new ChannelResponse(channel.login(), channel.displayName(), channel.url(), channel.connectedAt());
    }
}

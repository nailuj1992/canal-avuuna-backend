package co.com.canalavuuna.api.rest.clip.dto;

import co.com.canalavuuna.model.twitch.clip.ClipSyncState;
import co.com.canalavuuna.model.twitch.clip.ClipsStatus;

import java.time.Instant;

/** @param lastError por que fallo la ultima sincronizacion; null si salio bien. */
public record ClipsStatusResponse(boolean configured, ChannelResponse channel, Instant lastRunAt,
                                  Instant lastSuccessAt, String lastError, long clipCount, long hiddenCount) {

    public static ClipsStatusResponse from(ClipsStatus status) {
        ClipSyncState sync = status.sync();
        return new ClipsStatusResponse(status.configured(), ChannelResponse.from(status.channel()),
                sync == null ? null : sync.lastRunAt(), sync == null ? null : sync.lastSuccessAt(),
                sync == null ? null : sync.lastError(), status.clipCount(), status.hiddenCount());
    }
}

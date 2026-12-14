package co.com.canalavuuna.model.twitch.clip;

import co.com.canalavuuna.model.twitch.TwitchChannel;

import java.time.Instant;

/** Resumen publico: el canal (null si no hay), cuantos clips se muestran y la ultima actualizacion. */
public record ClipsInfo(TwitchChannel channel, long clipCount, Instant lastSyncedAt) {
}

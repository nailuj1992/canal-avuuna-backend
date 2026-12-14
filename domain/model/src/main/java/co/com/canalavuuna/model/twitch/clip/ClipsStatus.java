package co.com.canalavuuna.model.twitch.clip;

import co.com.canalavuuna.model.twitch.TwitchChannel;

/**
 * Estado para el panel.
 *
 * @param configured hay aplicacion de Twitch (client id y secret).
 * @param channel    null si no hay canal.
 * @param sync       null si nunca se sincronizo.
 */
public record ClipsStatus(boolean configured, TwitchChannel channel, ClipSyncState sync, long clipCount,
                          long hiddenCount) {
}

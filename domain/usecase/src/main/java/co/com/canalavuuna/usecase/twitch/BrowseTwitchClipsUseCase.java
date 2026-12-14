package co.com.canalavuuna.usecase.twitch;

import co.com.canalavuuna.model.shared.PageResult;
import co.com.canalavuuna.model.twitch.clip.ClipOrder;
import co.com.canalavuuna.model.twitch.clip.ClipSyncState;
import co.com.canalavuuna.model.twitch.clip.ClipsInfo;
import co.com.canalavuuna.model.twitch.clip.TwitchClip;
import co.com.canalavuuna.model.twitch.gateways.TwitchChannelRepository;
import co.com.canalavuuna.model.twitch.gateways.TwitchClipRepository;

/** Los clips del sitio publico: sin los ocultos. Tamaño de pagina entre 1 y {@value #MAX_SIZE}. */
public class BrowseTwitchClipsUseCase {

    public static final int MAX_SIZE = 48;

    private final TwitchChannelRepository channels;
    private final TwitchClipRepository clips;

    public BrowseTwitchClipsUseCase(TwitchChannelRepository channels, TwitchClipRepository clips) {
        this.channels = channels;
        this.clips = clips;
    }

    public ClipsInfo info() {
        return new ClipsInfo(channels.find().orElse(null), clips.count(false),
                clips.findSyncState().map(ClipSyncState::lastSuccessAt).orElse(null));
    }

    public PageResult<TwitchClip> list(ClipOrder order, int page, int size) {
        return clips.find(order == null ? ClipOrder.POPULAR : order, false, Math.max(page, 0),
                Math.clamp(size, 1, MAX_SIZE));
    }
}

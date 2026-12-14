package co.com.canalavuuna.usecase.twitch;

import co.com.canalavuuna.model.shared.PageResult;
import co.com.canalavuuna.model.twitch.TwitchChannel;
import co.com.canalavuuna.model.twitch.TwitchLogins;
import co.com.canalavuuna.model.twitch.TwitchUser;
import co.com.canalavuuna.model.twitch.clip.ClipOrder;
import co.com.canalavuuna.model.twitch.clip.ClipsStatus;
import co.com.canalavuuna.model.twitch.clip.TwitchClip;
import co.com.canalavuuna.model.twitch.exceptions.ClipNotFoundException;
import co.com.canalavuuna.model.twitch.exceptions.ClipSyncTooSoonException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchNotConfiguredException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchRequestFailedException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchUserNotFoundException;
import co.com.canalavuuna.model.twitch.gateways.TwitchChannelRepository;
import co.com.canalavuuna.model.twitch.gateways.TwitchClient;
import co.com.canalavuuna.model.twitch.gateways.TwitchClipRepository;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

/** Los clips desde el panel: el canal, sincronizar, y ocultar o mostrar cada clip (los ocultos no salen en el sitio). */
public class ManageTwitchClipsUseCase {

    /** Un minuto minimo entre sincronizaciones pedidas desde el panel. */
    static final Duration COOLDOWN = Duration.ofMinutes(1);
    public static final int MAX_SIZE = 48;

    private final TwitchClient twitch;
    private final TwitchChannelRepository channels;
    private final TwitchClipRepository clips;
    private final SyncTwitchClipsUseCase sync;
    private final Clock clock;

    public ManageTwitchClipsUseCase(TwitchClient twitch, TwitchChannelRepository channels, TwitchClipRepository clips,
                                    SyncTwitchClipsUseCase sync, Clock clock) {
        this.twitch = twitch;
        this.channels = channels;
        this.clips = clips;
        this.sync = sync;
        this.clock = clock;
    }

    public ClipsStatus status() {
        return new ClipsStatus(twitch.isConfigured(), channels.find().orElse(null),
                clips.findSyncState().orElse(null), clips.count(true), clips.countHidden());
    }

    /**
     * Toma los clips de {@code login}. Si cambia de canal, borra los clips del anterior. Luego sincroniza; si Twitch
     * falla en ese paso, el canal queda conectado y el error se ve en el estado.
     */
    public ClipsStatus connect(String login) {
        if (!twitch.isConfigured()) {
            throw new TwitchNotConfiguredException();
        }
        TwitchUser user = twitch.findUser(TwitchLogins.normalize(login)).orElseThrow(TwitchUserNotFoundException::new);
        Optional<TwitchChannel> previous = channels.find();
        if (previous.filter(p -> p.broadcasterId().equals(user.id())).isEmpty()) {
            clips.deleteAll();
        }
        channels.save(TwitchChannel.of(user, clock.instant()));
        try {
            sync.execute();
        } catch (TwitchRequestFailedException ignored) {
            // Queda en el estado.
        }
        return status();
    }

    /** Quita el canal y sus clips (la lista de ocultos se conserva). */
    public ClipsStatus disconnect() {
        channels.delete();
        clips.deleteAll();
        return status();
    }

    public ClipsStatus syncNow() {
        clips.findSyncState()
                .filter(state -> state.lastRunAt() != null
                        && state.lastRunAt().plus(COOLDOWN).isAfter(clock.instant()))
                .ifPresent(state -> {
                    throw new ClipSyncTooSoonException();
                });
        sync.execute();
        return status();
    }

    /** Todos, tambien los ocultos. */
    public PageResult<TwitchClip> list(ClipOrder order, int page, int size) {
        return clips.find(order == null ? ClipOrder.POPULAR : order, true, Math.max(page, 0),
                Math.clamp(size, 1, MAX_SIZE));
    }

    public void setHidden(String clipId, boolean hidden) {
        if (!TwitchClip.isValidId(clipId) || !clips.exists(clipId)) {
            throw new ClipNotFoundException();
        }
        clips.setHidden(clipId, hidden);
    }
}

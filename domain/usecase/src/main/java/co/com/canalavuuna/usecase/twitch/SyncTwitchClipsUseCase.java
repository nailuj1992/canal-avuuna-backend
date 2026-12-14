package co.com.canalavuuna.usecase.twitch;

import co.com.canalavuuna.model.twitch.TwitchChannel;
import co.com.canalavuuna.model.twitch.clip.ClipSyncState;
import co.com.canalavuuna.model.twitch.clip.TwitchClip;
import co.com.canalavuuna.model.twitch.exceptions.ClipSyncRunningException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchChannelMissingException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchNotConfiguredException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchRequestFailedException;
import co.com.canalavuuna.model.twitch.gateways.TwitchChannelRepository;
import co.com.canalavuuna.model.twitch.gateways.TwitchClient;
import co.com.canalavuuna.model.twitch.gateways.TwitchClipRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Copia los clips del canal de Twitch a la base de datos. Cada vez recorre todos (unas decenas de llamadas para un
 * canal pequeño): asi se actualizan las vistas y desaparecen los que se borraron en Twitch. Twitch los devuelve por
 * vistas y no por fecha, asi que se piden por intervalos de {@link #WINDOW} desde {@link #CLIPS_EPOCH}.
 * Si una llamada falla no se toca lo guardado.
 */
public class SyncTwitchClipsUseCase {

    /** Antes de esta fecha Twitch no tenia clips. */
    static final Instant CLIPS_EPOCH = Instant.parse("2016-01-01T00:00:00Z");
    static final Duration WINDOW = Duration.ofDays(120);

    private final TwitchClient twitch;
    private final TwitchChannelRepository channels;
    private final TwitchClipRepository clips;
    private final Clock clock;
    private final ReentrantLock lock = new ReentrantLock();

    public SyncTwitchClipsUseCase(TwitchClient twitch, TwitchChannelRepository channels, TwitchClipRepository clips,
                                  Clock clock) {
        this.twitch = twitch;
        this.channels = channels;
        this.clips = clips;
        this.clock = clock;
    }

    /**
     * Lo llama el job: sin aplicacion de Twitch, sin canal o con otra sincronizacion en curso no hace nada.
     *
     * @throws TwitchRequestFailedException si Twitch fallo (tambien queda en el estado).
     */
    public void scheduled() {
        if (!twitch.isConfigured() || channels.find().isEmpty() || !lock.tryLock()) {
            return;
        }
        try {
            channels.find().ifPresent(this::run);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Sincroniza ya.
     *
     * @return cuantos clips hay ahora.
     * @throws TwitchRequestFailedException si Twitch fallo (queda en el estado; lo guardado no cambia).
     */
    public int execute() {
        if (!twitch.isConfigured()) {
            throw new TwitchNotConfiguredException();
        }
        TwitchChannel channel = channels.find().orElseThrow(TwitchChannelMissingException::new);
        if (!lock.tryLock()) {
            throw new ClipSyncRunningException();
        }
        try {
            return run(channel);
        } finally {
            lock.unlock();
        }
    }

    private int run(TwitchChannel channel) {
        Instant now = clock.instant();
        ClipSyncState previous = clips.findSyncState().orElse(new ClipSyncState(null, null, null));
        try {
            Map<String, TwitchClip> found = new LinkedHashMap<>();
            for (Instant from = CLIPS_EPOCH; from.isBefore(now); from = from.plus(WINDOW)) {
                Instant to = from.plus(WINDOW).isAfter(now) ? now : from.plus(WINDOW);
                for (TwitchClip clip : twitch.clips(channel.broadcasterId(), from, to)) {
                    if (TwitchClip.isValidId(clip.id())) {
                        found.putIfAbsent(clip.id(), clip);
                    }
                }
            }
            // El canal pudo cambiar mientras tanto: no mezclar clips de dos canales.
            if (channels.find().filter(c -> c.broadcasterId().equals(channel.broadcasterId())).isEmpty()) {
                return (int) clips.count(true);
            }
            clips.replaceAll(new ArrayList<>(found.values()));
            clips.saveSyncState(ClipSyncState.succeeded(clock.instant()));
            return found.size();
        } catch (TwitchRequestFailedException e) {
            clips.saveSyncState(previous.failed(e.getDetail(), clock.instant()));
            throw e;
        }
    }
}

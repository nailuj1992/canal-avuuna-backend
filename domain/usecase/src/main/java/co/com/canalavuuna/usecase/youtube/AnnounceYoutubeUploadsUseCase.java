package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.youtube.LiveStatus;
import co.com.canalavuuna.model.youtube.TrackedUpload;
import co.com.canalavuuna.model.youtube.TrackedUpload.Status;
import co.com.canalavuuna.model.youtube.UploadState;
import co.com.canalavuuna.model.youtube.VideoRelease;
import co.com.canalavuuna.model.youtube.gateways.ShortsDetector;
import co.com.canalavuuna.model.youtube.gateways.TrackedUploadRepository;
import co.com.canalavuuna.model.youtube.gateways.YoutubeChannelSource;
import co.com.canalavuuna.usecase.discord.DeliverAnnouncementUseCase;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Anuncia en el canal de Discord de YouTube los videos y Shorts nuevos, y los estrenos (premieres) cuando empiezan. Lo
 * llama un job cada pocos minutos: mira los ultimos videos subidos y los estrenos que estan esperando.
 *
 * <p>Cada video se decide una sola vez ({@link TrackedUpload}): un estreno programado queda PENDING hasta que empieza.
 * La primera pasada (tabla vacia) solo registra lo que ya existe, sin anunciarlo. Los directos de YouTube no se anuncian
 * (los directos se anuncian desde Twitch).
 *
 * <p>Un video se marca como anunciado solo despues de que Discord acepto el aviso: si el envio falla, la pasada se
 * detiene y el video se reintenta en la siguiente.
 */
public class AnnounceYoutubeUploadsUseCase {

    /** Ultimos videos subidos que se miran en cada pasada. */
    static final int WINDOW = 10;
    /** Estrenos esperando que se miran en cada pasada. */
    static final int PENDING_LIMIT = 20;
    /** Por pasada (limite del webhook de Discord: unas 5 peticiones cada 2 s). */
    static final int BATCH = 5;
    /** Un video que salio hace mas que esto ya no es novedad (p. ej. el back estuvo caido): no se anuncia. */
    static final Duration STALE_AFTER = Duration.ofDays(2);
    /** Si youtube.com no confirma si es un Short, se decide por la duracion. */
    static final int FALLBACK_SHORT_SECONDS = 60;

    private final YoutubeChannelSource source;
    private final TrackedUploadRepository tracked;
    private final ShortsDetector shorts;
    private final DeliverAnnouncementUseCase delivery;
    private final Clock clock;

    public AnnounceYoutubeUploadsUseCase(YoutubeChannelSource source, TrackedUploadRepository tracked,
                                         ShortsDetector shorts, DeliverAnnouncementUseCase delivery, Clock clock) {
        this.source = source;
        this.tracked = tracked;
        this.shorts = shorts;
        this.delivery = delivery;
        this.clock = clock;
    }

    /** @return cuantos videos se anunciaron. Sin YouTube configurado no hace nada. */
    public int execute() {
        if (!source.isConfigured()) {
            return 0;
        }
        Instant now = clock.instant();
        List<String> latest = source.latestUploadIds(WINDOW);
        if (tracked.isEmpty()) {
            seed(latest, now);
            return 0;
        }
        List<TrackedUpload> waiting = tracked.findPending(PENDING_LIMIT);
        // El mas viejo primero: los anuncios salen en el orden en que se subieron.
        Set<String> candidates = new LinkedHashSet<>(waiting.stream().map(TrackedUpload::videoId).toList());
        List<String> oldestFirst = new ArrayList<>(latest);
        Collections.reverse(oldestFirst);
        candidates.addAll(oldestFirst);
        Map<String, TrackedUpload> known = tracked.findByIds(candidates);
        List<String> toCheck = candidates.stream()
                .filter(id -> !known.containsKey(id) || known.get(id).status() == Status.PENDING)
                .toList();
        if (toCheck.isEmpty()) {
            return 0;
        }
        Map<String, UploadState> states = source.fetchUploadStates(toCheck).stream()
                .collect(Collectors.toMap(UploadState::id, Function.identity(), (a, b) -> a));
        DiscordChannel channel = delivery.channel(DiscordPurpose.YOUTUBE).orElse(null);
        int announced = 0;
        for (String id : toCheck) {
            TrackedUpload previous = known.get(id);
            UploadState state = states.get(id);
            if (state == null) {
                // Ya no es publico o se borro. Uno nuevo puede ser un video aun privado: se vuelve a mirar.
                if (previous != null) {
                    tracked.save(TrackedUpload.decided(previous, id, Status.SKIPPED, now));
                }
                continue;
            }
            if (state.live() == LiveStatus.UPCOMING) {
                if (previous == null || !Objects.equals(previous.scheduledStart(), state.scheduledStart())) {
                    tracked.save(previous == null ? TrackedUpload.pending(id, state.scheduledStart(), now)
                            : new TrackedUpload(id, Status.PENDING, state.scheduledStart(), previous.firstSeenAt(),
                            now));
                }
                continue;
            }
            VideoRelease release = release(state, previous, now);
            if (release == null || channel == null) {
                tracked.save(TrackedUpload.decided(previous, id, Status.SKIPPED, now));
                continue;
            }
            if (announced == BATCH) {
                return announced;
            }
            delivery.deliver(channel, release);
            announced++;
            tracked.save(TrackedUpload.decided(previous, id, Status.ANNOUNCED, clock.instant()));
        }
        return announced;
    }

    /** null = no se anuncia. */
    private VideoRelease release(UploadState state, TrackedUpload previous, Instant now) {
        if (state.live() == LiveStatus.LIVE) {
            // Un estreno acaba de empezar. Un directo de YouTube (sin duracion) no se anuncia.
            return state.isPremiere() ? new VideoRelease(state.id(), state.title(), MessageKind.PREMIERE) : null;
        }
        if (state.durationSeconds() == 0) {
            // La grabacion de un directo ya terminado.
            return null;
        }
        // Un estreno que termino sin que lo vieramos empezar (back caido): se anuncia como video si aun es reciente.
        Instant releasedAt = previous != null && previous.scheduledStart() != null ? previous.scheduledStart()
                : state.publishedAt();
        if (releasedAt == null || releasedAt.isBefore(now.minus(STALE_AFTER))) {
            return null;
        }
        MessageKind kind = isShort(state) ? MessageKind.SHORT : MessageKind.VIDEO;
        return new VideoRelease(state.id(), state.title(), kind);
    }

    private boolean isShort(UploadState state) {
        return state.couldBeShort()
                && shorts.isShort(state.id()).orElse(state.durationSeconds() <= FALLBACK_SHORT_SECONDS);
    }

    /** Primera pasada: lo que ya esta subido no se anuncia; los estrenos programados si, cuando empiecen. */
    private void seed(List<String> latest, Instant now) {
        if (latest.isEmpty()) {
            return;
        }
        for (UploadState state : source.fetchUploadStates(latest)) {
            tracked.save(state.live() == LiveStatus.UPCOMING
                    ? TrackedUpload.pending(state.id(), state.scheduledStart(), now)
                    : TrackedUpload.decided(null, state.id(), Status.SKIPPED, now));
        }
    }
}

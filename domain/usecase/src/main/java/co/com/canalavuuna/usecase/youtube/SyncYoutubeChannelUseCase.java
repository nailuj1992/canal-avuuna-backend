package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.youtube.ChannelSnapshot;
import co.com.canalavuuna.model.youtube.Playlist;
import co.com.canalavuuna.model.youtube.SyncRun;
import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.VideoDetails;
import co.com.canalavuuna.model.youtube.exceptions.SyncAlreadyRunningException;
import co.com.canalavuuna.model.youtube.exceptions.YoutubeNotConfiguredException;
import co.com.canalavuuna.model.youtube.gateways.ShortsDetector;
import co.com.canalavuuna.model.youtube.gateways.SyncRunRepository;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;
import co.com.canalavuuna.model.youtube.gateways.YoutubeChannelSource;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Trae el canal de YouTube y reemplaza el catalogo local. En dos pasos: {@link #begin} reserva la ejecucion (una sola a
 * la vez en esta instancia) y registra la corrida; {@link #complete} hace el trabajo, que puede tardar, y la cierra.
 * Un fallo nunca deja el catalogo a medias: se reemplaza entero o no se toca.
 */
public class SyncYoutubeChannelUseCase {

    private final YoutubeChannelSource source;
    private final ShortsDetector shortsDetector;
    private final VideoCatalogRepository catalog;
    private final SyncRunRepository runs;
    private final IdGenerator idGenerator;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public SyncYoutubeChannelUseCase(YoutubeChannelSource source, ShortsDetector shortsDetector,
                                     VideoCatalogRepository catalog, SyncRunRepository runs,
                                     IdGenerator idGenerator, Clock clock) {
        this.source = source;
        this.shortsDetector = shortsDetector;
        this.catalog = catalog;
        this.runs = runs;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    /** Sincroniza de principio a fin en el hilo actual (la tarea programada). */
    public SyncRun execute(SyncRun.Trigger trigger) {
        return complete(begin(trigger));
    }

    public SyncRun begin(SyncRun.Trigger trigger) {
        if (!source.isConfigured()) {
            throw new YoutubeNotConfiguredException();
        }
        if (!running.compareAndSet(false, true)) {
            throw new SyncAlreadyRunningException();
        }
        try {
            return runs.save(SyncRun.start(idGenerator.newId(), trigger, clock.instant()));
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
    }

    public SyncRun complete(SyncRun run) {
        try {
            ChannelSnapshot snapshot = source.fetchChannel();
            if (snapshot.videos().isEmpty() && catalog.countVideos() > 0) {
                // Un canal con videos no queda vacio de un dia para otro: mas probable un fallo de la API.
                throw new IllegalStateException("YouTube returned no videos; the catalog was kept as it was");
            }
            List<Video> videos = classify(snapshot.videos());
            Set<String> ids = videos.stream().map(Video::id).collect(Collectors.toSet());
            List<Playlist> playlists = snapshot.playlists().stream()
                    .map(p -> p.keepingOnly(ids))
                    .filter(p -> !p.videoIds().isEmpty())
                    .toList();
            catalog.replaceCatalog(videos, playlists);
            int shorts = (int) videos.stream().filter(Video::isShort).count();
            run.succeed(videos.size() - shorts, shorts, playlists.size(), clock.instant());
        } catch (RuntimeException e) {
            run.fail(describe(e), clock.instant());
        } finally {
            try {
                runs.save(run);
            } finally {
                running.set(false);
            }
        }
        return run;
    }

    public boolean isRunning() {
        return running.get();
    }

    /** Tras un reinicio, las corridas que quedaron en RUNNING ya no terminaran: se marcan como fallidas. */
    public void markInterruptedRuns() {
        for (SyncRun run : runs.findRunning()) {
            run.fail("Interrupted by a restart", clock.instant());
            runs.save(run);
        }
    }

    /**
     * Solo se pregunta a youtube.com por los videos que podrian ser Shorts y aun no estan confirmados: en la primera
     * sincronizacion son todos los cortos; despues, solo los nuevos.
     */
    private List<Video> classify(List<VideoDetails> details) {
        Map<String, Boolean> verified = catalog.findVerifiedShortFlags();
        return details.stream().map(d -> {
            Boolean known = verified.get(d.id());
            if (known != null) {
                return Video.of(d, known, true);
            }
            if (!d.couldBeShort()) {
                return Video.of(d, false, true);
            }
            return shortsDetector.isShort(d.id())
                    .map(isShort -> Video.of(d, isShort, true))
                    .orElseGet(() -> Video.estimated(d));
        }).toList();
    }

    private static String describe(RuntimeException e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }
}

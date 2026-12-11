package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.youtube.ChannelSnapshot;
import co.com.canalavuuna.model.youtube.Playlist;
import co.com.canalavuuna.model.youtube.SyncRun;
import co.com.canalavuuna.model.youtube.VideoDetails;
import co.com.canalavuuna.model.youtube.exceptions.SyncAlreadyRunningException;
import co.com.canalavuuna.model.youtube.exceptions.SyncTooSoonException;
import co.com.canalavuuna.model.youtube.exceptions.YoutubeNotConfiguredException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SyncYoutubeChannelUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    private final YoutubeFakes.Source source = new YoutubeFakes.Source();
    private final YoutubeFakes.Detector detector = new YoutubeFakes.Detector();
    private final YoutubeFakes.Catalog catalog = new YoutubeFakes.Catalog();
    private final YoutubeFakes.Runs runs = new YoutubeFakes.Runs();
    private final MutableClock clock = new MutableClock(NOW);
    private final SyncYoutubeChannelUseCase sync = new SyncYoutubeChannelUseCase(source, detector, catalog, runs,
            UUID::randomUUID, clock);

    private static VideoDetails video(String id, int seconds, int day) {
        return new VideoDetails(id, "Video " + id, Instant.parse("2026-01-01T00:00:00Z").plusSeconds(day * 86400L),
                seconds, "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg", 10L);
    }

    private static Playlist playlist(String id, String... videoIds) {
        return new Playlist(id, "Playlist " + id, "", null, NOW, List.of(videoIds));
    }

    @Test
    void classifiesShortsAndKeepsOnlyCatalogVideosInPlaylists() {
        detector.answers.put("short000001", Optional.of(true));
        detector.answers.put("clip0000001", Optional.of(false));
        source.snapshot = () -> new ChannelSnapshot(
                List.of(video("long0000001", 900, 1), video("short000001", 45, 2), video("clip0000001", 120, 3)),
                List.of(playlist("PL1", "long0000001", "foreign0001", "clip0000001"), playlist("PL2", "private0001")));

        SyncRun run = sync.execute(SyncRun.Trigger.MANUAL);

        assertThat(run.getStatus()).isEqualTo(SyncRun.Status.SUCCESS);
        assertThat(run.getVideoCount()).isEqualTo(2);
        assertThat(run.getShortCount()).isEqualTo(1);
        assertThat(run.getPlaylistCount()).isEqualTo(1);
        assertThat(catalog.playlists.getFirst().videoIds()).containsExactly("long0000001", "clip0000001");
        // El video largo no se consulta: no puede ser Short.
        assertThat(detector.asked).containsExactlyInAnyOrder("short000001", "clip0000001");
        assertThat(sync.isRunning()).isFalse();
    }

    @Test
    void verifiedVideosAreNotCheckedAgainButUnverifiedOnesAre() {
        source.snapshot = () -> new ChannelSnapshot(List.of(video("short000001", 45, 1), video("maybe000001", 50, 2)),
                List.of());
        detector.answers.put("short000001", Optional.of(true));
        sync.execute(SyncRun.Trigger.SCHEDULED);
        assertThat(catalog.videos.get("maybe000001").isShort()).isTrue();      // estimado por duracion
        assertThat(catalog.videos.get("maybe000001").shortVerified()).isFalse();

        detector.asked.clear();
        sync.execute(SyncRun.Trigger.SCHEDULED);

        assertThat(detector.asked).containsExactly("maybe000001");
    }

    @Test
    void failureKeepsTheCatalogAndRecordsTheError() {
        source.snapshot = () -> new ChannelSnapshot(List.of(video("long0000001", 900, 1)), List.of());
        sync.execute(SyncRun.Trigger.SCHEDULED);
        source.snapshot = () -> {
            throw new IllegalStateException("YouTube API videos: HTTP 403 (quotaExceeded)");
        };

        SyncRun run = sync.execute(SyncRun.Trigger.MANUAL);

        assertThat(run.getStatus()).isEqualTo(SyncRun.Status.FAILED);
        assertThat(run.getError()).contains("quotaExceeded");
        assertThat(catalog.videos).containsKey("long0000001");
        assertThat(sync.isRunning()).isFalse();
    }

    @Test
    void anEmptyAnswerDoesNotWipeAnExistingCatalog() {
        source.snapshot = () -> new ChannelSnapshot(List.of(video("long0000001", 900, 1)), List.of());
        sync.execute(SyncRun.Trigger.SCHEDULED);
        source.snapshot = () -> new ChannelSnapshot(List.of(), List.of());

        assertThat(sync.execute(SyncRun.Trigger.SCHEDULED).getStatus()).isEqualTo(SyncRun.Status.FAILED);
        assertThat(catalog.videos).hasSize(1);
    }

    @Test
    void refusesWhenNotConfiguredOrAlreadyRunning() {
        source.configured = false;
        assertThatThrownBy(() -> sync.begin(SyncRun.Trigger.MANUAL)).isInstanceOf(YoutubeNotConfiguredException.class);

        source.configured = true;
        SyncRun first = sync.begin(SyncRun.Trigger.MANUAL);
        assertThatThrownBy(() -> sync.begin(SyncRun.Trigger.MANUAL)).isInstanceOf(SyncAlreadyRunningException.class);
        sync.complete(first);
        assertThat(sync.isRunning()).isFalse();
    }

    @Test
    void runsLeftRunningByARestartAreMarkedFailed() {
        runs.save(SyncRun.start(UUID.randomUUID(), SyncRun.Trigger.SCHEDULED, NOW));

        sync.markInterruptedRuns();

        assertThat(runs.findRunning()).isEmpty();
        assertThat(runs.findLatest().orElseThrow().getError()).contains("restart");
    }

    @Test
    void manualRequestRunsInTheBackgroundWithACooldown() {
        source.snapshot = () -> new ChannelSnapshot(List.of(video("long0000001", 900, 1)), List.of());
        List<Runnable> queued = new ArrayList<>();
        RequestYoutubeSyncUseCase request = new RequestYoutubeSyncUseCase(sync, runs, queued::add, clock);

        SyncRun started = request.execute();
        assertThat(started.isRunning()).isTrue();
        assertThat(catalog.videos).isEmpty();
        queued.getFirst().run();
        assertThat(catalog.videos).hasSize(1);

        assertThatThrownBy(request::execute).isInstanceOf(SyncTooSoonException.class);
        clock.now = NOW.plusSeconds(61);
        assertThat(request.execute().isRunning()).isTrue();
    }
}

package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.youtube.LiveStatus;
import co.com.canalavuuna.model.youtube.TrackedUpload;
import co.com.canalavuuna.model.youtube.TrackedUpload.Status;
import co.com.canalavuuna.model.youtube.UploadState;
import co.com.canalavuuna.model.youtube.gateways.TrackedUploadRepository;
import co.com.canalavuuna.usecase.discord.DiscordFakes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnnounceYoutubeUploadsUseCaseTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T15:00:00Z"));
    private final YoutubeFakes.Source source = new YoutubeFakes.Source();
    private final YoutubeFakes.Detector shorts = new YoutubeFakes.Detector();
    private final Tracked tracked = new Tracked();
    private final DiscordFakes.Setup discord = new DiscordFakes.Setup(clock);
    private final AnnounceYoutubeUploadsUseCase announce = new AnnounceYoutubeUploadsUseCase(source, tracked, shorts,
            discord.delivery, clock);

    @BeforeEach
    void connectedWithOneOldVideo() {
        discord.connect(DiscordPurpose.YOUTUBE, clock.instant());
        source.upload(video("viejo", 600, clock.instant().minus(Duration.ofDays(30))));
        assertThat(announce.execute()).isZero();
        assertThat(tracked.rows).containsOnlyKeys("viejo");
    }

    private UploadState video(String id, int seconds, Instant publishedAt) {
        return new UploadState(id, "Video " + id, publishedAt, seconds, LiveStatus.NONE, null);
    }

    private UploadState premiere(String id, LiveStatus live, Instant start) {
        return new UploadState(id, "Estreno " + id, clock.instant().minus(Duration.ofDays(1)), 900, live, start);
    }

    private void advance(Duration duration) {
        clock.now = clock.now.plus(duration);
    }

    @Test
    void firstRunOnlyRemembersWhatAlreadyExists() {
        assertThat(discord.client.sent).isEmpty();
        assertThat(tracked.rows.get("viejo").status()).isEqualTo(Status.SKIPPED);
    }

    @Test
    void newVideoAndShortAreAnnouncedOnceWithTheirLinks() {
        source.upload(video("v1", 600, clock.instant()));
        source.upload(video("s1", 40, clock.instant()));
        shorts.answers.put("s1", Optional.of(true));

        assertThat(announce.execute()).isEqualTo(2);
        assertThat(announce.execute()).isZero();

        assertThat(discord.client.links()).containsExactly("https://youtu.be/v1",
                "https://www.youtube.com/shorts/s1");
        assertThat(discord.client.sent.getFirst().message().content()).startsWith("📺 ¡Nuevo video!");
        assertThat(discord.client.sent.get(1).message().content()).startsWith("📱 Nuevo Short");
        assertThat(tracked.rows.get("v1").status()).isEqualTo(Status.ANNOUNCED);
        // Un video largo no se le pregunta a youtube.com.
        assertThat(shorts.asked).containsExactly("s1");
    }

    @Test
    void shortDetectionFallsBackToDurationWhenYoutubeDoesNotAnswer() {
        source.upload(video("corto", 50, clock.instant()));
        source.upload(video("medio", 120, clock.instant()));

        announce.execute();

        assertThat(discord.client.links()).containsExactly("https://www.youtube.com/shorts/corto",
                "https://youtu.be/medio");
    }

    @Test
    void premiereIsAnnouncedOnlyWhenItStarts() {
        Instant start = clock.instant().plus(Duration.ofHours(3));
        source.upload(premiere("p1", LiveStatus.UPCOMING, start));

        assertThat(announce.execute()).isZero();
        assertThat(tracked.rows.get("p1").status()).isEqualTo(Status.PENDING);

        // Ya no esta entre los ultimos subidos, pero se sigue mirando por estar pendiente.
        for (int i = 0; i < AnnounceYoutubeUploadsUseCase.WINDOW; i++) {
            source.upload(video("old" + i, 600, clock.instant().minus(Duration.ofDays(10))));
        }
        advance(Duration.ofHours(3));
        source.states.put("p1", premiere("p1", LiveStatus.LIVE, start));

        assertThat(announce.execute()).isEqualTo(1);
        assertThat(discord.client.links()).containsExactly("https://youtu.be/p1");
        assertThat(discord.client.sent.getFirst().message().content()).startsWith("🎬 ¡El estreno ya empezó!");

        // Al terminar no se anuncia de nuevo.
        source.states.put("p1", premiere("p1", LiveStatus.NONE, null));
        assertThat(announce.execute()).isZero();
        assertThat(tracked.rows.get("p1").status()).isEqualTo(Status.ANNOUNCED);
    }

    @Test
    void premiereScheduledBeforeTheFirstRunIsStillAnnounced() {
        Tracked fresh = new Tracked();
        AnnounceYoutubeUploadsUseCase first = new AnnounceYoutubeUploadsUseCase(source, fresh, shorts,
                discord.delivery, clock);
        source.upload(premiere("p0", LiveStatus.UPCOMING, clock.instant().plus(Duration.ofHours(1))));

        first.execute();
        assertThat(fresh.rows.get("p0").status()).isEqualTo(Status.PENDING);

        source.states.put("p0", premiere("p0", LiveStatus.LIVE, clock.instant()));
        assertThat(first.execute()).isEqualTo(1);
    }

    @Test
    void premiereMissedWhileDownIsAnnouncedAsAVideoIfRecent() {
        Instant start = clock.instant().plus(Duration.ofMinutes(10));
        source.upload(premiere("p1", LiveStatus.UPCOMING, start));
        announce.execute();

        advance(Duration.ofHours(2));
        source.states.put("p1", premiere("p1", LiveStatus.NONE, null));

        assertThat(announce.execute()).isEqualTo(1);
        assertThat(discord.client.sent.getFirst().message().content()).startsWith("📺 ¡Nuevo video!");
    }

    @Test
    void youtubeLivestreamsAndTheirRecordingsAreNotAnnounced() {
        source.upload(new UploadState("live", "Directo", clock.instant(), 0, LiveStatus.LIVE, clock.instant()));
        source.upload(new UploadState("vod", "Grabacion", clock.instant(), 0, LiveStatus.NONE, null));

        assertThat(announce.execute()).isZero();
        assertThat(tracked.rows.get("live").status()).isEqualTo(Status.SKIPPED);
        assertThat(tracked.rows.get("vod").status()).isEqualTo(Status.SKIPPED);
    }

    @Test
    void oldVideosAndVideosWithoutChannelAreSkipped() {
        source.upload(video("antiguo", 600, clock.instant().minus(Duration.ofDays(3))));
        assertThat(announce.execute()).isZero();
        assertThat(tracked.rows.get("antiguo").status()).isEqualTo(Status.SKIPPED);

        discord.channels.delete(DiscordPurpose.YOUTUBE);
        source.upload(video("sin-canal", 600, clock.instant()));
        assertThat(announce.execute()).isZero();
        assertThat(tracked.rows.get("sin-canal").status()).isEqualTo(Status.SKIPPED);
    }

    @Test
    void privateVideoIsCheckedAgainUntilItIsPublic() {
        source.upload(video("privado", 600, clock.instant()));
        source.states.remove("privado");

        assertThat(announce.execute()).isZero();
        assertThat(tracked.rows).doesNotContainKey("privado");

        source.states.put("privado", video("privado", 600, clock.instant()));
        assertThat(announce.execute()).isEqualTo(1);
    }

    @Test
    void failedAnnouncementIsRetriedNextRun() {
        source.upload(video("v1", 600, clock.instant()));
        discord.client.failNext = true;

        assertThatThrownBy(announce::execute).isInstanceOf(DiscordRequestFailedException.class);
        assertThat(tracked.rows).doesNotContainKey("v1");
        assertThat(discord.channels.get(DiscordPurpose.YOUTUBE).lastError()).isEqualTo("HTTP 500: boom");

        assertThat(announce.execute()).isEqualTo(1);
        assertThat(discord.channels.get(DiscordPurpose.YOUTUBE).lastError()).isNull();
    }

    @Test
    void sendsAtMostOneBatchPerRunOldestFirst() {
        for (int i = 0; i < AnnounceYoutubeUploadsUseCase.BATCH + 2; i++) {
            source.upload(video("v" + i, 600, clock.instant()));
        }

        assertThat(announce.execute()).isEqualTo(AnnounceYoutubeUploadsUseCase.BATCH);
        assertThat(announce.execute()).isEqualTo(2);
        assertThat(discord.client.links()).startsWith("https://youtu.be/v0", "https://youtu.be/v1");
    }

    @Test
    void withoutYoutubeConfiguredNothingHappens() {
        source.configured = false;
        source.upload(video("v1", 600, clock.instant()));

        assertThat(announce.execute()).isZero();
        assertThat(tracked.rows).doesNotContainKey("v1");
    }

    static final class Tracked implements TrackedUploadRepository {
        final Map<String, TrackedUpload> rows = new HashMap<>();

        @Override
        public boolean isEmpty() {
            return rows.isEmpty();
        }

        @Override
        public Map<String, TrackedUpload> findByIds(Collection<String> videoIds) {
            return videoIds.stream().filter(rows::containsKey)
                    .collect(Collectors.toMap(id -> id, rows::get));
        }

        @Override
        public List<TrackedUpload> findPending(int limit) {
            return rows.values().stream().filter(r -> r.status() == Status.PENDING)
                    .sorted(Comparator.comparing(TrackedUpload::scheduledStart)).limit(limit).toList();
        }

        @Override
        public void save(TrackedUpload upload) {
            rows.put(upload.videoId(), upload);
        }
    }
}

package co.com.canalavuuna.usecase.twitch;

import co.com.canalavuuna.model.twitch.TwitchChannel;
import co.com.canalavuuna.model.twitch.clip.ClipOrder;
import co.com.canalavuuna.model.twitch.clip.ClipsStatus;
import co.com.canalavuuna.model.twitch.clip.TwitchClip;
import co.com.canalavuuna.model.twitch.exceptions.ClipNotFoundException;
import co.com.canalavuuna.model.twitch.exceptions.ClipSyncTooSoonException;
import co.com.canalavuuna.model.twitch.exceptions.InvalidTwitchLoginException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchChannelMissingException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchNotConfiguredException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchRequestFailedException;
import co.com.canalavuuna.model.twitch.exceptions.TwitchUserNotFoundException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TwitchClipsUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");
    private Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final ClipFakes.Twitch twitch = new ClipFakes.Twitch();
    private final ClipFakes.Channels channels = new ClipFakes.Channels();
    private final ClipFakes.Clips clips = new ClipFakes.Clips();
    private final SyncTwitchClipsUseCase sync = new SyncTwitchClipsUseCase(twitch, channels, clips,
            new DelegatingClock());
    private final ManageTwitchClipsUseCase manage = new ManageTwitchClipsUseCase(twitch, channels, clips, sync,
            new DelegatingClock());
    private final BrowseTwitchClipsUseCase browse = new BrowseTwitchClipsUseCase(channels, clips);

    @Test
    void connectingSavesTheChannelAndSyncsEveryClipFromAllWindows() {
        twitch.clips.put("b-nailuj_", List.of(ClipFakes.clip("Old", 5, "2017-03-01T10:00:00Z"),
                ClipFakes.clip("Popular", 900, "2025-06-01T10:00:00Z"),
                ClipFakes.clip("Fresh", 10, "2026-12-14T11:00:00Z")));

        ClipsStatus status = manage.connect("  Nailuj_ ");

        assertThat(status.channel().login()).isEqualTo("nailuj_");
        assertThat(status.clipCount()).isEqualTo(3);
        assertThat(status.sync().lastSuccessAt()).isEqualTo(NOW);
        assertThat(twitch.windows.getFirst()[0]).isEqualTo(SyncTwitchClipsUseCase.CLIPS_EPOCH);
        assertThat(twitch.windows.getLast()[1]).isEqualTo(NOW);
        for (int i = 1; i < twitch.windows.size(); i++) {
            assertThat(twitch.windows.get(i)[0]).isEqualTo(twitch.windows.get(i - 1)[1]);
        }
        assertThat(browse.list(ClipOrder.POPULAR, 0, 10).items()).extracting(TwitchClip::id)
                .containsExactly("Popular", "Fresh", "Old");
        assertThat(browse.list(ClipOrder.RECENT, 0, 10).items()).extracting(TwitchClip::id)
                .containsExactly("Fresh", "Popular", "Old");
        assertThat(browse.info().clipCount()).isEqualTo(3);
        assertThat(browse.info().lastSyncedAt()).isEqualTo(NOW);
    }

    @Test
    void connectValidatesTheLoginAndConfiguration() {
        assertThatThrownBy(() -> manage.connect("no valido!")).isInstanceOf(InvalidTwitchLoginException.class);
        assertThatThrownBy(() -> manage.connect("nadie")).isInstanceOf(TwitchUserNotFoundException.class);
        twitch.configured = false;
        assertThatThrownBy(() -> manage.connect("nailuj_")).isInstanceOf(TwitchNotConfiguredException.class);
        assertThat(channels.current).isNull();
    }

    @Test
    void aFailedSyncKeepsWhatWasStoredAndRecordsTheError() {
        twitch.clips.put("b-nailuj_", List.of(ClipFakes.clip("Keep", 5, "2026-01-01T10:00:00Z")));
        manage.connect("nailuj_");
        twitch.clips.put("b-nailuj_", List.of());
        twitch.failFrom = Instant.parse("2020-01-01T00:00:00Z");
        clock = Clock.fixed(NOW.plus(Duration.ofHours(3)), ZoneOffset.UTC);

        assertThatThrownBy(sync::scheduled).isInstanceOf(TwitchRequestFailedException.class);

        assertThat(clips.stored).containsOnlyKeys("Keep");
        assertThat(clips.state.lastError()).contains("HTTP 500");
        assertThat(clips.state.lastSuccessAt()).isEqualTo(NOW);
        assertThat(clips.state.lastRunAt()).isEqualTo(NOW.plus(Duration.ofHours(3)));
    }

    @Test
    void connectStaysConnectedWhenTheFirstSyncFails() {
        twitch.failFrom = SyncTwitchClipsUseCase.CLIPS_EPOCH;

        ClipsStatus status = manage.connect("nailuj_");

        assertThat(status.channel().login()).isEqualTo("nailuj_");
        assertThat(status.sync().lastError()).isNotBlank();
        assertThat(status.sync().lastSuccessAt()).isNull();
    }

    @Test
    void aSyncDropsClipsDeletedOnTwitchAndChangingChannelDropsTheOldOnes() {
        twitch.clips.put("b-nailuj_", List.of(ClipFakes.clip("A", 1, "2026-01-01T10:00:00Z"),
                ClipFakes.clip("B", 2, "2026-02-01T10:00:00Z")));
        twitch.clips.put("b-otro", List.of(ClipFakes.clip("C", 3, "2026-03-01T10:00:00Z")));
        manage.connect("nailuj_");
        twitch.clips.put("b-nailuj_", List.of(ClipFakes.clip("B", 7, "2026-02-01T10:00:00Z")));

        sync.scheduled();

        assertThat(clips.stored).containsOnlyKeys("B");
        assertThat(clips.stored.get("B").viewCount()).isEqualTo(7);

        manage.connect("otro");

        assertThat(clips.stored).containsOnlyKeys("C");
    }

    @Test
    void hiddenClipsStayInThePanelButLeaveTheSite() {
        twitch.clips.put("b-nailuj_", List.of(ClipFakes.clip("Ok", 1, "2026-01-01T10:00:00Z"),
                ClipFakes.clip("Bad", 2, "2026-02-01T10:00:00Z")));
        manage.connect("nailuj_");

        manage.setHidden("Bad", true);

        assertThat(browse.list(ClipOrder.POPULAR, 0, 10).items()).extracting(TwitchClip::id).containsExactly("Ok");
        assertThat(browse.info().clipCount()).isEqualTo(1);
        assertThat(manage.list(ClipOrder.POPULAR, 0, 10).items())
                .extracting(TwitchClip::id, TwitchClip::hidden)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Bad", true),
                        org.assertj.core.groups.Tuple.tuple("Ok", false));
        assertThat(manage.status().hiddenCount()).isEqualTo(1);
        assertThatThrownBy(() -> manage.setHidden("Missing", true)).isInstanceOf(ClipNotFoundException.class);
        assertThatThrownBy(() -> manage.setHidden("../x", true)).isInstanceOf(ClipNotFoundException.class);

        manage.setHidden("Bad", false);

        assertThat(browse.list(ClipOrder.POPULAR, 0, 10).total()).isEqualTo(2);
    }

    @Test
    void manualSyncNeedsAChannelAndWaitsAMinute() {
        assertThatThrownBy(manage::syncNow).isInstanceOf(TwitchChannelMissingException.class);
        manage.connect("nailuj_");

        assertThatThrownBy(manage::syncNow).isInstanceOf(ClipSyncTooSoonException.class);

        clock = Clock.fixed(NOW.plus(Duration.ofMinutes(2)), ZoneOffset.UTC);
        assertThat(manage.syncNow().sync().lastSuccessAt()).isEqualTo(NOW.plus(Duration.ofMinutes(2)));
    }

    @Test
    void scheduledSyncDoesNothingWithoutChannelOrConfiguration() {
        sync.scheduled();
        channels.current = new TwitchChannel("b-x", "x_x", "X", NOW);
        twitch.configured = false;
        sync.scheduled();

        assertThat(twitch.windows).isEmpty();
        assertThat(clips.state).isNull();
    }

    @Test
    void disconnectRemovesTheChannelAndClipsButRemembersHiddenOnes() {
        twitch.clips.put("b-nailuj_", List.of(ClipFakes.clip("Bad", 2, "2026-02-01T10:00:00Z")));
        manage.connect("nailuj_");
        manage.setHidden("Bad", true);

        ClipsStatus status = manage.disconnect();

        assertThat(status.channel()).isNull();
        assertThat(status.clipCount()).isZero();
        assertThat(clips.hiddenIds()).containsExactly("Bad");
        assertThat(browse.info().channel()).isNull();
    }

    /** El reloj del caso de uso sigue al del test (que cambia entre pasos). */
    private final class DelegatingClock extends Clock {
        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return clock.instant();
        }
    }
}

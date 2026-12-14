package co.com.canalavuuna.usecase.twitch;

import co.com.canalavuuna.model.twitch.TwitchLiveSettings;
import co.com.canalavuuna.model.twitch.exceptions.InvalidTwitchLiveSettingsException;
import co.com.canalavuuna.model.twitch.gateways.TwitchLiveSettingsRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ManageTwitchLiveSettingsUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-14T15:00:00Z");
    private final Saved saved = new Saved();
    private final ManageTwitchLiveSettingsUseCase manage = new ManageTwitchLiveSettingsUseCase(saved,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void waitsOneMinuteUntilChangedInThePanel() {
        assertThat(manage.settings().announceDelaySeconds()).isEqualTo(60);

        assertThat(manage.update(90).announceDelaySeconds()).isEqualTo(90);

        assertThat(manage.settings().announceDelaySeconds()).isEqualTo(90);
        assertThat(saved.at).isEqualTo(NOW);
        assertThat(manage.update(0).announceDelaySeconds()).isZero();
        assertThat(manage.update(600).announceDelaySeconds()).isEqualTo(600);
    }

    @Test
    void rejectsWaitsOutOfRangeWithoutSaving() {
        assertThatThrownBy(() -> manage.update(-1)).isInstanceOf(InvalidTwitchLiveSettingsException.class);
        assertThatThrownBy(() -> manage.update(601)).isInstanceOf(InvalidTwitchLiveSettingsException.class);

        assertThat(saved.settings).isNull();
    }

    private static final class Saved implements TwitchLiveSettingsRepository {
        TwitchLiveSettings settings;
        Instant at;

        @Override
        public Optional<TwitchLiveSettings> find() {
            return Optional.ofNullable(settings);
        }

        @Override
        public void save(TwitchLiveSettings settings, Instant at) {
            this.settings = settings;
            this.at = at;
        }
    }
}

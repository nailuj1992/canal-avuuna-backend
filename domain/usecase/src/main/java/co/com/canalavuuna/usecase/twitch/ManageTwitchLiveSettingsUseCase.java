package co.com.canalavuuna.usecase.twitch;

import co.com.canalavuuna.model.twitch.TwitchLiveSettings;
import co.com.canalavuuna.model.twitch.gateways.TwitchLiveSettingsRepository;

import java.time.Clock;

/** Los ajustes de los avisos de directo (cuanto esperar antes de anunciar), desde el panel. */
public class ManageTwitchLiveSettingsUseCase {

    private final TwitchLiveSettingsRepository repository;
    private final Clock clock;

    public ManageTwitchLiveSettingsUseCase(TwitchLiveSettingsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Los guardados o, si nunca se guardaron, los de por defecto. */
    public TwitchLiveSettings settings() {
        return repository.find().orElse(TwitchLiveSettings.DEFAULTS);
    }

    /** @throws co.com.canalavuuna.model.twitch.exceptions.InvalidTwitchLiveSettingsException fuera de 0..600 s. */
    public TwitchLiveSettings update(int announceDelaySeconds) {
        TwitchLiveSettings settings = new TwitchLiveSettings(announceDelaySeconds);
        repository.save(settings, clock.instant());
        return settings;
    }
}

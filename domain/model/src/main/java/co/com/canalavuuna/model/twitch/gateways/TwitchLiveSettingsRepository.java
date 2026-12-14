package co.com.canalavuuna.model.twitch.gateways;

import co.com.canalavuuna.model.twitch.TwitchLiveSettings;

import java.time.Instant;
import java.util.Optional;

public interface TwitchLiveSettingsRepository {

    /** Vacio si nunca se guardaron (se usan los valores por defecto). */
    Optional<TwitchLiveSettings> find();

    /** Reemplaza los que hubiera. */
    void save(TwitchLiveSettings settings, Instant at);
}

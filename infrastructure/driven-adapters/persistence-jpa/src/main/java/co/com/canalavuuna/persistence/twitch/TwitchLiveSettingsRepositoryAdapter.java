package co.com.canalavuuna.persistence.twitch;

import co.com.canalavuuna.model.twitch.TwitchLiveSettings;
import co.com.canalavuuna.model.twitch.gateways.TwitchLiveSettingsRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Repository
public class TwitchLiveSettingsRepositoryAdapter implements TwitchLiveSettingsRepository {

    private final TwitchLiveSettingsJpaRepository jpa;

    public TwitchLiveSettingsRepositoryAdapter(TwitchLiveSettingsJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TwitchLiveSettings> find() {
        return jpa.findById(TwitchLiveSettingsEntity.SINGLETON)
                .map(e -> new TwitchLiveSettings(e.getAnnounceDelaySeconds()));
    }

    @Override
    @Transactional
    public void save(TwitchLiveSettings settings, Instant at) {
        TwitchLiveSettingsEntity e = jpa.findById(TwitchLiveSettingsEntity.SINGLETON)
                .orElseGet(TwitchLiveSettingsEntity::new);
        e.setId(TwitchLiveSettingsEntity.SINGLETON);
        e.setAnnounceDelaySeconds(settings.announceDelaySeconds());
        e.setUpdatedAt(at);
        jpa.save(e);
    }
}

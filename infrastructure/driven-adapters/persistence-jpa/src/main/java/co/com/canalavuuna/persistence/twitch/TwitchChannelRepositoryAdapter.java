package co.com.canalavuuna.persistence.twitch;

import co.com.canalavuuna.model.twitch.TwitchChannel;
import co.com.canalavuuna.model.twitch.gateways.TwitchChannelRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class TwitchChannelRepositoryAdapter implements TwitchChannelRepository {

    private final TwitchChannelJpaRepository jpa;

    public TwitchChannelRepositoryAdapter(TwitchChannelJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TwitchChannel> find() {
        return jpa.findById(TwitchChannelEntity.SINGLETON).map(e -> new TwitchChannel(e.getBroadcasterId(),
                e.getLogin(), e.getDisplayName(), e.getConnectedAt()));
    }

    @Override
    @Transactional
    public void save(TwitchChannel channel) {
        TwitchChannelEntity e = jpa.findById(TwitchChannelEntity.SINGLETON).orElseGet(TwitchChannelEntity::new);
        e.setId(TwitchChannelEntity.SINGLETON);
        e.setBroadcasterId(channel.broadcasterId());
        e.setLogin(channel.login());
        e.setDisplayName(channel.displayName());
        e.setConnectedAt(channel.connectedAt());
        jpa.save(e);
    }

    @Override
    @Transactional
    public void delete() {
        jpa.deleteAllInBatch();
    }
}

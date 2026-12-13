package co.com.canalavuuna.persistence.twitch;

import co.com.canalavuuna.model.twitch.TwitchSubscription;
import co.com.canalavuuna.model.twitch.gateways.TwitchSubscriptionRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Repository
public class TwitchSubscriptionRepositoryAdapter implements TwitchSubscriptionRepository {

    private final TwitchSubscriptionJpaRepository jpa;

    public TwitchSubscriptionRepositoryAdapter(TwitchSubscriptionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TwitchSubscription> find() {
        return jpa.findById(TwitchSubscriptionEntity.SINGLETON).map(e -> new TwitchSubscription(e.getBroadcasterId(),
                e.getLogin(), e.getDisplayName(), e.getSubscriptionId(), e.getSecret(), e.getStatus(),
                e.getLastStreamId(), e.getLastAnnouncedAt(), e.getConnectedAt(), e.getCheckedAt()));
    }

    @Override
    @Transactional
    public void save(TwitchSubscription s) {
        TwitchSubscriptionEntity e = jpa.findById(TwitchSubscriptionEntity.SINGLETON)
                .orElseGet(TwitchSubscriptionEntity::new);
        // El ultimo directo anunciado solo lo cambian claimStream y releaseStream (atomicos): guardar un estado leido
        // antes no debe deshacer un anuncio. Si cambia el canal, se toma el del modelo.
        boolean sameChannel = s.broadcasterId().equals(e.getBroadcasterId());
        e.setId(TwitchSubscriptionEntity.SINGLETON);
        e.setBroadcasterId(s.broadcasterId());
        e.setLogin(s.login());
        e.setDisplayName(s.displayName());
        e.setSubscriptionId(s.subscriptionId());
        e.setSecret(s.secret());
        e.setStatus(s.status());
        if (!sameChannel) {
            e.setLastStreamId(s.lastStreamId());
            e.setLastAnnouncedAt(s.lastAnnouncedAt());
        }
        e.setConnectedAt(s.connectedAt());
        e.setCheckedAt(s.checkedAt());
        jpa.save(e);
    }

    @Override
    @Transactional
    public void delete() {
        jpa.deleteAllInBatch();
    }

    @Override
    @Transactional
    public boolean claimStream(String broadcasterId, String streamId, Instant at) {
        return jpa.claimStream(broadcasterId, streamId, at) > 0;
    }

    @Override
    @Transactional
    public void releaseStream(String broadcasterId, String streamId) {
        jpa.releaseStream(broadcasterId, streamId);
    }
}

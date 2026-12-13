package co.com.canalavuuna.model.twitch.gateways;

import co.com.canalavuuna.model.twitch.TwitchSubscription;

import java.time.Instant;
import java.util.Optional;

public interface TwitchSubscriptionRepository {

    Optional<TwitchSubscription> find();

    /** Reemplaza la que hubiera. */
    void save(TwitchSubscription subscription);

    void delete();

    /**
     * Marca {@code streamId} como el ultimo directo anunciado. false si ya lo era (aviso repetido de Twitch) o si el
     * canal ya no es {@code broadcasterId}: en ese caso no se anuncia.
     */
    boolean claimStream(String broadcasterId, String streamId, Instant at);

    /** Deshace {@link #claimStream} (el anuncio fallo) para que un reintento pueda anunciarlo. */
    void releaseStream(String broadcasterId, String streamId);
}

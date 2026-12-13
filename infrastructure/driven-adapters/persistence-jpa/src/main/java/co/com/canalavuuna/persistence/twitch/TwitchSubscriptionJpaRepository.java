package co.com.canalavuuna.persistence.twitch;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface TwitchSubscriptionJpaRepository extends JpaRepository<TwitchSubscriptionEntity, Short> {

    /** Atomico: si Twitch manda el mismo aviso dos veces a la vez, solo uno lo reclama. */
    @Modifying
    @Query("update TwitchSubscriptionEntity s set s.lastStreamId = :streamId, s.lastAnnouncedAt = :at"
            + " where s.broadcasterId = :broadcasterId and (s.lastStreamId is null or s.lastStreamId <> :streamId)")
    int claimStream(@Param("broadcasterId") String broadcasterId, @Param("streamId") String streamId,
                    @Param("at") Instant at);

    @Modifying
    @Query("update TwitchSubscriptionEntity s set s.lastStreamId = null, s.lastAnnouncedAt = null"
            + " where s.broadcasterId = :broadcasterId and s.lastStreamId = :streamId")
    int releaseStream(@Param("broadcasterId") String broadcasterId, @Param("streamId") String streamId);
}

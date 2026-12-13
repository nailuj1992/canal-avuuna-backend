package co.com.canalavuuna.persistence.discord;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface DiscordChannelJpaRepository extends JpaRepository<DiscordChannelEntity, Short> {

    @Modifying
    @Query("update DiscordChannelEntity c set c.lastError = :error, c.lastErrorAt = :at where c.webhookId = :webhookId")
    int recordResult(@Param("webhookId") String webhookId, @Param("error") String error, @Param("at") Instant at);
}

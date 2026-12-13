package co.com.canalavuuna.persistence.discord;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import co.com.canalavuuna.model.discord.DiscordPurpose;

import java.time.Instant;

@Entity
@Table(schema = "discord", name = "webhook")
@Getter
@Setter
@NoArgsConstructor
public class DiscordChannelEntity {

    /** Hay como mucho un canal por tipo de anuncio. */
    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private DiscordPurpose purpose;

    @Column(name = "webhook_id", nullable = false, length = 20)
    private String webhookId;

    @Column(name = "webhook_token", nullable = false, length = 200)
    private String webhookToken;

    @Column(name = "guild_id", nullable = false, length = 20)
    private String guildId;

    @Column(name = "channel_id", nullable = false, length = 20)
    private String channelId;

    @Column(name = "webhook_name", length = 100)
    private String webhookName;

    @Column(name = "connected_at", nullable = false)
    private Instant connectedAt;

    @Column(name = "last_error", length = 300)
    private String lastError;

    @Column(name = "last_error_at")
    private Instant lastErrorAt;

    /** Sin el token. */
    @Override
    public String toString() {
        return "DiscordChannelEntity[purpose=" + purpose + ", webhookId=" + webhookId + ", channelId=" + channelId + "]";
    }
}

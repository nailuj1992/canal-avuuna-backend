package co.com.canalavuuna.persistence.discord;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(schema = "discord", name = "channel")
@Getter
@Setter
@NoArgsConstructor
public class DiscordChannelEntity {

    /** Siempre 1: hay como mucho un canal. */
    static final short SINGLETON = 1;

    @Id
    private Short id;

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

    @Column(name = "role_id", length = 20)
    private String roleId;

    @Column(name = "connected_at", nullable = false)
    private Instant connectedAt;

    @Column(name = "last_error", length = 300)
    private String lastError;

    @Column(name = "last_error_at")
    private Instant lastErrorAt;

    /** Sin el token. */
    @Override
    public String toString() {
        return "DiscordChannelEntity[webhookId=" + webhookId + ", channelId=" + channelId + "]";
    }
}

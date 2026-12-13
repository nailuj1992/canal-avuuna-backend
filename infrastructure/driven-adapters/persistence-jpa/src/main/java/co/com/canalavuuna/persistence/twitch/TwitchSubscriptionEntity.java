package co.com.canalavuuna.persistence.twitch;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(schema = "twitch", name = "subscription")
@Getter
@Setter
@NoArgsConstructor
public class TwitchSubscriptionEntity {

    /** Siempre 1: hay como mucho un canal de Twitch. */
    static final short SINGLETON = 1;

    @Id
    private Short id;

    @Column(name = "broadcaster_id", nullable = false, length = 20)
    private String broadcasterId;

    @Column(nullable = false, length = 25)
    private String login;

    @Column(name = "display_name", length = 100)
    private String displayName;

    @Column(name = "subscription_id", length = 64)
    private String subscriptionId;

    @Column(nullable = false, length = 100)
    private String secret;

    @Column(nullable = false, length = 64)
    private String status;

    @Column(name = "last_stream_id", length = 64)
    private String lastStreamId;

    @Column(name = "last_announced_at")
    private Instant lastAnnouncedAt;

    @Column(name = "connected_at", nullable = false)
    private Instant connectedAt;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

    /** Sin el secreto. */
    @Override
    public String toString() {
        return "TwitchSubscriptionEntity[login=" + login + ", subscriptionId=" + subscriptionId + "]";
    }
}

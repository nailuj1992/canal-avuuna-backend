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
@Table(schema = "twitch", name = "channel")
@Getter
@Setter
@NoArgsConstructor
public class TwitchChannelEntity {

    /** Siempre 1: hay como mucho un canal. */
    static final short SINGLETON = 1;

    @Id
    private Short id;

    @Column(name = "broadcaster_id", nullable = false, length = 20)
    private String broadcasterId;

    @Column(nullable = false, length = 25)
    private String login;

    @Column(name = "display_name", length = 100)
    private String displayName;

    @Column(name = "connected_at", nullable = false)
    private Instant connectedAt;
}

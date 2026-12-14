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
@Table(schema = "twitch", name = "live_settings")
@Getter
@Setter
@NoArgsConstructor
public class TwitchLiveSettingsEntity {

    /** Siempre 1: hay como mucho una fila. */
    static final short SINGLETON = 1;

    @Id
    private Short id;

    @Column(name = "announce_delay_seconds", nullable = false)
    private int announceDelaySeconds;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

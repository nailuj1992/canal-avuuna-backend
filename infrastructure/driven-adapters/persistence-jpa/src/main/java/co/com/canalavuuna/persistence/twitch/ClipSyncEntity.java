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
@Table(schema = "twitch", name = "clip_sync")
@Getter
@Setter
@NoArgsConstructor
public class ClipSyncEntity {

    static final short SINGLETON = 1;

    @Id
    private Short id;

    @Column(name = "last_run_at", nullable = false)
    private Instant lastRunAt;

    @Column(name = "last_success_at")
    private Instant lastSuccessAt;

    @Column(name = "last_error", length = 500)
    private String lastError;
}

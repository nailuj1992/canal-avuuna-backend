package co.com.canalavuuna.persistence.youtube;

import co.com.canalavuuna.model.youtube.SyncRun;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "youtube", name = "sync_run")
@Getter
@Setter
@NoArgsConstructor
public class SyncRunEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false, length = 20)
    private SyncRun.Trigger trigger;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SyncRun.Status status;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "video_count", nullable = false)
    private int videoCount;

    @Column(name = "short_count", nullable = false)
    private int shortCount;

    @Column(name = "playlist_count", nullable = false)
    private int playlistCount;

    @Column(name = "error", length = 500)
    private String error;
}

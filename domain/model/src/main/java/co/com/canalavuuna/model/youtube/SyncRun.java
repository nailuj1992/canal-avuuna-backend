package co.com.canalavuuna.model.youtube;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/** Una ejecucion de la sincronizacion con YouTube, para el panel: cuando, como termino y que trajo. */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SyncRun {

    public enum Status { RUNNING, SUCCESS, FAILED }

    public enum Trigger { SCHEDULED, MANUAL }

    /** Tope del mensaje de error guardado. */
    static final int MAX_ERROR = 500;

    private final UUID id;
    private final Trigger trigger;
    private final Instant startedAt;
    private Status status;
    private Instant finishedAt;
    private int videoCount;
    private int shortCount;
    private int playlistCount;
    private String error;

    public static SyncRun start(UUID id, Trigger trigger, Instant now) {
        return SyncRun.builder().id(id).trigger(trigger).startedAt(now).status(Status.RUNNING).build();
    }

    public void succeed(int videos, int shorts, int playlists, Instant now) {
        this.status = Status.SUCCESS;
        this.videoCount = videos;
        this.shortCount = shorts;
        this.playlistCount = playlists;
        this.finishedAt = now;
    }

    public void fail(String reason, Instant now) {
        this.status = Status.FAILED;
        String text = reason == null || reason.isBlank() ? "Unknown error" : reason.strip();
        this.error = text.length() > MAX_ERROR ? text.substring(0, MAX_ERROR) : text;
        this.finishedAt = now;
    }

    public boolean isRunning() {
        return status == Status.RUNNING;
    }
}

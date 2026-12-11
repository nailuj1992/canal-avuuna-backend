package co.com.canalavuuna.api.rest.youtube.dto;

import co.com.canalavuuna.model.youtube.SyncRun;

import java.time.Instant;
import java.util.UUID;

public record SyncRunResponse(UUID id, SyncRun.Trigger trigger, SyncRun.Status status, Instant startedAt,
                              Instant finishedAt, int videoCount, int shortCount, int playlistCount, String error) {

    public static SyncRunResponse from(SyncRun run) {
        if (run == null) {
            return null;
        }
        return new SyncRunResponse(run.getId(), run.getTrigger(), run.getStatus(), run.getStartedAt(),
                run.getFinishedAt(), run.getVideoCount(), run.getShortCount(), run.getPlaylistCount(),
                run.getError());
    }
}

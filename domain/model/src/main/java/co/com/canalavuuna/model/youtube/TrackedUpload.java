package co.com.canalavuuna.model.youtube;

import java.time.Instant;

/**
 * Lo que ya se decidio sobre un video subido, para anunciarlo una sola vez.
 *
 * @param scheduledStart hora programada, mientras es un estreno o directo PENDING.
 */
public record TrackedUpload(String videoId, Status status, Instant scheduledStart, Instant firstSeenAt,
                            Instant updatedAt) {

    public enum Status {
        /** Estreno o directo programado: se anuncia cuando empiece. */
        PENDING,
        ANNOUNCED,
        /** No se anuncia: ya existia, es viejo, se dejo de ver o no habia canal conectado. */
        SKIPPED
    }

    public static TrackedUpload pending(String videoId, Instant scheduledStart, Instant now) {
        return new TrackedUpload(videoId, Status.PENDING, scheduledStart, now, now);
    }

    public static TrackedUpload decided(TrackedUpload previous, String videoId, Status status, Instant now) {
        return new TrackedUpload(videoId, status, null, previous == null ? now : previous.firstSeenAt(), now);
    }
}

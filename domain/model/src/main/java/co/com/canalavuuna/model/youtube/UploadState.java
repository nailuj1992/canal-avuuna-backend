package co.com.canalavuuna.model.youtube;

import java.time.Instant;

/**
 * Lo que dice la API de un video publico subido al canal, en este momento.
 *
 * @param durationSeconds 0 en un directo; en un estreno (premiere) es la del video, que ya esta subido.
 * @param scheduledStart  hora programada de un estreno o directo; null en un video normal.
 */
public record UploadState(String id, String title, Instant publishedAt, int durationSeconds, LiveStatus live,
                          Instant scheduledStart) {

    /** Un estreno es un video ya subido que se emite como directo: tiene duracion. Un directo no. */
    public boolean isPremiere() {
        return durationSeconds > 0;
    }

    /** Mismo criterio que el catalogo: solo los cortos pueden ser Shorts (y YouTube lo confirma). */
    public boolean couldBeShort() {
        return live == LiveStatus.NONE && durationSeconds > 0 && durationSeconds <= VideoDetails.SHORTS_MAX_SECONDS;
    }
}

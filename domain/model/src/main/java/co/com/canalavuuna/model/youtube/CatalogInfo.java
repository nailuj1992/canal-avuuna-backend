package co.com.canalavuuna.model.youtube;

import java.time.Instant;

/** Resumen publico del catalogo: enlace al canal, totales y ultima actualizacion (null si nunca se sincronizo). */
public record CatalogInfo(String channelUrl, long videoCount, long shortCount, int playlistCount,
                          Instant lastSyncedAt) {
}

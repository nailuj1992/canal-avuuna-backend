package co.com.canalavuuna.model.youtube;

import java.time.Instant;

/** Playlist para listar: datos y cantidad de videos del catalogo que contiene. */
public record PlaylistSummary(String id, String title, String description, String thumbnailUrl, Instant publishedAt,
                              int videoCount) {
}

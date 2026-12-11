package co.com.canalavuuna.model.youtube;

import java.time.Instant;
import java.util.List;

/** Playlist publica del canal. {@code videoIds} conserva el orden de la playlist en YouTube. */
public record Playlist(String id, String title, String description, String thumbnailUrl, Instant publishedAt,
                       List<String> videoIds) {

    public Playlist {
        videoIds = List.copyOf(videoIds);
    }

    /** La misma playlist solo con los videos que estan en el catalogo (quita privados, borrados o de otros canales). */
    public Playlist keepingOnly(java.util.Set<String> catalogIds) {
        return new Playlist(id, title, description, thumbnailUrl, publishedAt,
                videoIds.stream().filter(catalogIds::contains).distinct().toList());
    }
}

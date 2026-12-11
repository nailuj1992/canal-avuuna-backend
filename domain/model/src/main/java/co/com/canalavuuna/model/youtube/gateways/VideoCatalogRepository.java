package co.com.canalavuuna.model.youtube.gateways;

import co.com.canalavuuna.model.shared.PageResult;
import co.com.canalavuuna.model.youtube.Playlist;
import co.com.canalavuuna.model.youtube.PlaylistSummary;
import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.VideoKind;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface VideoCatalogRepository {

    /** Videos ya guardados cuya condicion de Short esta confirmada: id -> isShort. Evita volver a consultarlos. */
    Map<String, Boolean> findVerifiedShortFlags();

    long countVideos();

    /** Reemplaza el catalogo completo en una transaccion: lo que no venga en las listas se borra. */
    void replaceCatalog(List<Video> videos, List<Playlist> playlists);

    /** Videos de un tipo por fecha de publicacion (newestFirst: del mas reciente al mas antiguo). */
    PageResult<Video> findVideos(VideoKind kind, boolean newestFirst, int page, int size);

    long count(VideoKind kind);

    /** Playlists con al menos un video del catalogo, por fecha de creacion (mas reciente primero). */
    List<PlaylistSummary> findPlaylists();

    Optional<PlaylistSummary> findPlaylist(String playlistId);

    /** Videos de la playlist en el orden de YouTube. */
    List<Video> findPlaylistVideos(String playlistId);
}

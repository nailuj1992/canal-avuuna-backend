package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.youtube.PlaylistSummary;
import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.exceptions.PlaylistNotFoundException;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;

import java.util.List;

/** Una playlist con sus videos en el orden de YouTube. */
public class GetPlaylistUseCase {

    public record PlaylistWithVideos(PlaylistSummary playlist, List<Video> videos) {
    }

    private final VideoCatalogRepository catalog;

    public GetPlaylistUseCase(VideoCatalogRepository catalog) {
        this.catalog = catalog;
    }

    public PlaylistWithVideos execute(String playlistId) {
        PlaylistSummary playlist = catalog.findPlaylist(playlistId).orElseThrow(PlaylistNotFoundException::new);
        return new PlaylistWithVideos(playlist, catalog.findPlaylistVideos(playlistId));
    }
}

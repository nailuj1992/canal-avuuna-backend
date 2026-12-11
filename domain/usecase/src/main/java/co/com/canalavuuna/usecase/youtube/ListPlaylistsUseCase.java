package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.youtube.PlaylistSummary;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;

import java.util.List;

public class ListPlaylistsUseCase {

    private final VideoCatalogRepository catalog;

    public ListPlaylistsUseCase(VideoCatalogRepository catalog) {
        this.catalog = catalog;
    }

    public List<PlaylistSummary> execute() {
        return catalog.findPlaylists();
    }
}

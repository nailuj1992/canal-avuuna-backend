package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.shared.PageResult;
import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.VideoKind;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;

/** Catalogo en orden cronologico, paginado. Tamaño de pagina entre 1 y {@value #MAX_SIZE}. */
public class ListVideosUseCase {

    public static final int MAX_SIZE = 48;

    private final VideoCatalogRepository catalog;

    public ListVideosUseCase(VideoCatalogRepository catalog) {
        this.catalog = catalog;
    }

    public PageResult<Video> execute(VideoKind kind, boolean newestFirst, int page, int size) {
        return catalog.findVideos(kind == null ? VideoKind.VIDEO : kind, newestFirst, Math.max(page, 0),
                Math.clamp(size, 1, MAX_SIZE));
    }
}

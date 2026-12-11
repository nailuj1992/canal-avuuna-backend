package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.youtube.CatalogInfo;
import co.com.canalavuuna.model.youtube.SyncRun;
import co.com.canalavuuna.model.youtube.VideoKind;
import co.com.canalavuuna.model.youtube.gateways.SyncRunRepository;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;
import co.com.canalavuuna.model.youtube.gateways.YoutubeChannelSource;

/** Resumen publico del catalogo (cabecera de la pagina de videos). */
public class GetCatalogInfoUseCase {

    private final YoutubeChannelSource source;
    private final VideoCatalogRepository catalog;
    private final SyncRunRepository runs;

    public GetCatalogInfoUseCase(YoutubeChannelSource source, VideoCatalogRepository catalog, SyncRunRepository runs) {
        this.source = source;
        this.catalog = catalog;
        this.runs = runs;
    }

    public CatalogInfo execute() {
        return new CatalogInfo(source.channelUrl(), catalog.count(VideoKind.VIDEO), catalog.count(VideoKind.SHORT),
                catalog.findPlaylists().size(),
                runs.findLatestSuccessful().map(SyncRun::getFinishedAt).orElse(null));
    }
}

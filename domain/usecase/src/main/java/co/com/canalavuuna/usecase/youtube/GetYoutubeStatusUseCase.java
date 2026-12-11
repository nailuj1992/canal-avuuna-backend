package co.com.canalavuuna.usecase.youtube;

import co.com.canalavuuna.model.youtube.VideoKind;
import co.com.canalavuuna.model.youtube.YoutubeStatus;
import co.com.canalavuuna.model.youtube.gateways.SyncRunRepository;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;
import co.com.canalavuuna.model.youtube.gateways.YoutubeChannelSource;

/** Estado para el panel: configuracion, corrida en curso o ultima, y totales del catalogo. */
public class GetYoutubeStatusUseCase {

    private final YoutubeChannelSource source;
    private final VideoCatalogRepository catalog;
    private final SyncRunRepository runs;
    private final SyncYoutubeChannelUseCase sync;

    public GetYoutubeStatusUseCase(YoutubeChannelSource source, VideoCatalogRepository catalog,
                                   SyncRunRepository runs, SyncYoutubeChannelUseCase sync) {
        this.source = source;
        this.catalog = catalog;
        this.runs = runs;
        this.sync = sync;
    }

    public YoutubeStatus execute() {
        return new YoutubeStatus(source.isConfigured(), sync.isRunning(), source.channelUrl(),
                runs.findLatest().orElse(null), runs.findLatestSuccessful().orElse(null),
                catalog.count(VideoKind.VIDEO), catalog.count(VideoKind.SHORT), catalog.findPlaylists().size());
    }
}

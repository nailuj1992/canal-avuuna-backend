package co.com.canalavuuna.model.youtube;

/** Estado de la sincronizacion para el panel. {@code latestRun} y {@code lastSuccess} pueden ser null. */
public record YoutubeStatus(boolean configured, boolean running, String channelUrl, SyncRun latestRun,
                            SyncRun lastSuccess, long videoCount, long shortCount, int playlistCount) {
}

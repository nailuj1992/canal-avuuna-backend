package co.com.canalavuuna.api.rest.youtube.dto;

import co.com.canalavuuna.model.youtube.YoutubeStatus;

public record YoutubeStatusResponse(boolean configured, boolean running, String channelUrl, SyncRunResponse latestRun,
                                    SyncRunResponse lastSuccess, long videoCount, long shortCount,
                                    int playlistCount) {

    public static YoutubeStatusResponse from(YoutubeStatus s) {
        return new YoutubeStatusResponse(s.configured(), s.running(), s.channelUrl(),
                SyncRunResponse.from(s.latestRun()), SyncRunResponse.from(s.lastSuccess()), s.videoCount(),
                s.shortCount(), s.playlistCount());
    }
}

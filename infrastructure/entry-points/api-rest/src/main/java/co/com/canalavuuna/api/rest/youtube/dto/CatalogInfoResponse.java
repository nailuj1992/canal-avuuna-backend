package co.com.canalavuuna.api.rest.youtube.dto;

import co.com.canalavuuna.model.youtube.CatalogInfo;

import java.time.Instant;

public record CatalogInfoResponse(String channelUrl, long videoCount, long shortCount, int playlistCount,
                                  Instant lastSyncedAt) {

    public static CatalogInfoResponse from(CatalogInfo info) {
        return new CatalogInfoResponse(info.channelUrl(), info.videoCount(), info.shortCount(),
                info.playlistCount(), info.lastSyncedAt());
    }
}

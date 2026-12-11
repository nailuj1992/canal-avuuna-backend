package co.com.canalavuuna.api.rest.youtube.dto;

import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.VideoKind;

import java.time.Instant;

public record VideoResponse(String id, String title, Instant publishedAt, int durationSeconds, String thumbnailUrl,
                            Long viewCount, VideoKind kind) {

    public static VideoResponse from(Video video) {
        return new VideoResponse(video.id(), video.title(), video.publishedAt(), video.durationSeconds(),
                video.thumbnailUrl(), video.viewCount(), video.isShort() ? VideoKind.SHORT : VideoKind.VIDEO);
    }
}

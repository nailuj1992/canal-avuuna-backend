package co.com.canalavuuna.api.rest.youtube.dto;

import co.com.canalavuuna.model.youtube.PlaylistSummary;

import java.time.Instant;

public record PlaylistResponse(String id, String title, String description, String thumbnailUrl,
                               Instant publishedAt, int videoCount) {

    public static PlaylistResponse from(PlaylistSummary p) {
        return new PlaylistResponse(p.id(), p.title(), p.description(), p.thumbnailUrl(), p.publishedAt(),
                p.videoCount());
    }
}

package co.com.canalavuuna.api.rest.clip.dto;

import co.com.canalavuuna.model.twitch.clip.TwitchClip;

import java.time.Instant;

/** {@code hidden} solo es significativo en el panel (el sitio publico nunca recibe ocultos). */
public record ClipResponse(String id, String title, String creatorName, long viewCount, double durationSeconds,
                           Instant createdAt, String thumbnailUrl, String url, boolean hidden) {

    public static ClipResponse from(TwitchClip clip) {
        return new ClipResponse(clip.id(), clip.title(), clip.creatorName(), clip.viewCount(), clip.durationSeconds(),
                clip.createdAt(), clip.thumbnailUrl(), clip.url(), clip.hidden());
    }
}

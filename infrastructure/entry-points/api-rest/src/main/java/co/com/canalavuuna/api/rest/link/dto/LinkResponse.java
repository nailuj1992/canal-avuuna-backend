package co.com.canalavuuna.api.rest.link.dto;

import co.com.canalavuuna.model.link.Platform;
import co.com.canalavuuna.model.link.SocialLink;

import java.time.Instant;
import java.util.UUID;

/** Enlace para el panel: todos los campos. */
public record LinkResponse(UUID id, Platform platform, String label, String url, String description, boolean visible,
                           int position, Instant updatedAt) {

    public static LinkResponse from(SocialLink link) {
        return new LinkResponse(link.getId(), link.getPlatform(), link.getLabel(), link.getUrl(),
                link.getDescription(), link.isVisible(), link.getPosition(), link.getUpdatedAt());
    }
}

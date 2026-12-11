package co.com.canalavuuna.api.rest.link.dto;

import co.com.canalavuuna.model.link.Platform;
import co.com.canalavuuna.model.link.SocialLink;

import java.util.UUID;

/** Enlace para la pagina publica: sin datos internos (visibilidad, posicion, fechas). */
public record PublicLinkResponse(UUID id, Platform platform, String label, String url, String description) {

    public static PublicLinkResponse from(SocialLink link) {
        return new PublicLinkResponse(link.getId(), link.getPlatform(), link.getLabel(), link.getUrl(),
                link.getDescription());
    }
}

package co.com.canalavuuna.api.rest.link.dto;

import co.com.canalavuuna.model.link.LinkDraft;
import co.com.canalavuuna.model.link.Platform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Cuerpo de crear y editar enlace. El dominio ({@link LinkDraft}) vuelve a validar, incluida la URL https. */
public record LinkRequest(
        @NotNull Platform platform,
        @NotBlank @Size(max = LinkDraft.MAX_LABEL) String label,
        @NotBlank @Size(max = LinkDraft.MAX_URL) String url,
        @Size(max = LinkDraft.MAX_DESCRIPTION) String description,
        boolean visible) {

    public LinkDraft toDraft() {
        return new LinkDraft(platform, label, url, description, visible);
    }
}

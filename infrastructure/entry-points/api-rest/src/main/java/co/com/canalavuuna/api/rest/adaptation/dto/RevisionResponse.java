package co.com.canalavuuna.api.rest.adaptation.dto;

import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import com.fasterxml.jackson.annotation.JsonRawValue;

/**
 * Version editorial completa: el texto adaptado y el original del que deriva (version {@code sourceVersion}), ambos
 * como objetos JSON del editor.
 */
public record RevisionResponse(RevisionSummaryResponse revision, @JsonRawValue String content, String sourceTitle,
                               @JsonRawValue String sourceContent) {

    public static RevisionResponse from(AdaptationRevision r) {
        return new RevisionResponse(RevisionSummaryResponse.from(r), r.getContent(), r.getSourceTitle(),
                r.getSourceContent());
    }
}

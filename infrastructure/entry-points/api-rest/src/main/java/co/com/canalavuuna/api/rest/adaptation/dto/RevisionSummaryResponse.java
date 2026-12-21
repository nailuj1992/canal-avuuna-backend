package co.com.canalavuuna.api.rest.adaptation.dto;

import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.RevisionOrigin;
import co.com.canalavuuna.model.adaptation.RevisionStatus;

import java.time.Instant;
import java.util.UUID;

/** Version editorial sin su texto (listas e historial). */
public record RevisionSummaryResponse(UUID id, UUID adaptationId, int number, int sourceVersion, String title,
                                      int wordCount, RevisionOrigin origin, RevisionStatus status, int editVersion,
                                      UUID generationId, UUID baseRevisionId, Instant createdAt, Instant updatedAt,
                                      Instant reviewedAt) {

    public static RevisionSummaryResponse from(AdaptationRevision r) {
        return r == null ? null : new RevisionSummaryResponse(r.getId(), r.getAdaptationId(), r.getNumber(),
                r.getSourceVersion(), r.getTitle(), r.getWordCount(), r.getOrigin(), r.getStatus(),
                r.getEditVersion(), r.getGenerationId(), r.getBaseRevisionId(), r.getCreatedAt(), r.getUpdatedAt(),
                r.getReviewedAt());
    }
}

package co.com.canalavuuna.api.rest.adaptation.dto;

import co.com.canalavuuna.model.adaptation.AdaptationOverview;
import co.com.canalavuuna.model.adaptation.AdaptationStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Una adaptacion para el panel: estado derivado, version del original actual ({@code chapterVersion}) y si la vigente
 * quedo atras ({@code outdated}), la vigente, la publicada, las propuestas pendientes y la ultima generacion.
 * {@code lockVersion} se devuelve al aprobar, publicar o retirar.
 */
public record AdaptationResponse(UUID id, UUID chapterId, String locale, AdaptationStatus status, int chapterVersion,
                                 boolean outdated, int lockVersion, RevisionSummaryResponse current,
                                 RevisionSummaryResponse published, Instant publishedAt,
                                 List<RevisionSummaryResponse> pending, GenerationResponse lastGeneration,
                                 Instant createdAt, Instant updatedAt) {

    public static AdaptationResponse from(AdaptationOverview o) {
        var a = o.adaptation();
        return new AdaptationResponse(a.getId(), a.getChapterId(), a.getTargetLocale(), o.status(),
                o.chapterVersion(), o.outdated(), a.getLockVersion(), RevisionSummaryResponse.from(o.current()),
                RevisionSummaryResponse.from(o.published()), a.getPublishedAt(),
                o.pending().stream().map(RevisionSummaryResponse::from).toList(),
                GenerationResponse.from(o.lastGeneration()), a.getCreatedAt(), a.getUpdatedAt());
    }
}

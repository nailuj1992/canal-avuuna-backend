package co.com.canalavuuna.api.rest.adaptation.dto;

import co.com.canalavuuna.model.adaptation.MetadataAdaptation;
import co.com.canalavuuna.model.adaptation.MetadataGeneration;
import co.com.canalavuuna.model.adaptation.MetadataKind;
import co.com.canalavuuna.model.adaptation.MetadataText;
import co.com.canalavuuna.model.adaptation.RevisionOrigin;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.usecase.adaptation.ManageMetadataAdaptationsUseCase;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Traduccion del titulo y la descripcion de un relato o libro, para el panel: el original actual, la propuesta en
 * revision, lo publicado (y si el original cambio despues de cada uno) y las generaciones con IA con su coste.
 */
public record TitleAdaptationResponse(MetadataKind kind, UUID entityId, BookKind bookKind, String targetLocale,
                                      Text source, Text proposal, RevisionOrigin proposalOrigin, Instant proposedAt,
                                      boolean proposalOutdated, Text published, Instant publishedAt,
                                      boolean publishedOutdated, int lockVersion, List<Generation> generations) {

    public record Text(String title, String description) {

        static Text of(MetadataText text) {
            return text == null ? null : new Text(text.title(), text.description());
        }
    }

    public record Generation(UUID id, String provider, String model, String promptVersion, String status,
                             int attempts, int inputTokens, int outputTokens, BigDecimal estimatedCost,
                             String errorMessage, Instant createdAt) {

        static Generation of(MetadataGeneration g) {
            return new Generation(g.id(), g.provider(), g.model(), g.promptVersion(), g.status().name(), g.attempts(),
                    g.inputTokens(), g.outputTokens(), g.estimatedCost(), g.errorMessage(), g.createdAt());
        }
    }

    public static TitleAdaptationResponse from(ManageMetadataAdaptationsUseCase.Item item, String targetLocale) {
        return of(item.kind(), item.entityId(), item.bookKind(), targetLocale, item.source(), item.adaptation(),
                item.generations());
    }

    /** Tras una accion: sin el original ni el historial (el panel recarga la vista completa). */
    public static TitleAdaptationResponse from(MetadataAdaptation a) {
        return of(a.getKind(), a.getEntityId(), null, a.getTargetLocale(), null, a, List.of());
    }

    private static TitleAdaptationResponse of(MetadataKind kind, UUID entityId, BookKind bookKind, String locale,
                                              MetadataText source, MetadataAdaptation a,
                                              List<MetadataGeneration> generations) {
        boolean present = a != null;
        return new TitleAdaptationResponse(kind, entityId, bookKind, locale, Text.of(source),
                present ? Text.of(a.getProposed()) : null, present ? a.getProposedOrigin() : null,
                present ? a.getProposedAt() : null, present && source != null && a.isProposalOutdated(source),
                present ? Text.of(a.getPublished()) : null, present ? a.getPublishedAt() : null,
                present && source != null && a.isPublishedOutdated(source), present ? a.getLockVersion() : 0,
                generations.stream().map(Generation::of).toList());
    }
}

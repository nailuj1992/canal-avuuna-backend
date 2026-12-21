package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.AdaptationOverview;
import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.AdaptationStatus;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;
import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationGenerationRepository;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationRevisionRepository;

import java.util.List;
import java.util.UUID;

/** Arma la vista de una adaptacion (estado derivado incluido) a partir de sus datos guardados. */
final class AdaptationViews {

    private final AdaptationRevisionRepository revisions;
    private final AdaptationGenerationRepository generations;

    AdaptationViews(AdaptationRevisionRepository revisions, AdaptationGenerationRepository generations) {
        this.revisions = revisions;
        this.generations = generations;
    }

    AdaptationOverview overview(ChapterAdaptation adaptation, int chapterVersion) {
        AdaptationRevision current = find(adaptation.getCurrentRevisionId());
        AdaptationRevision published = adaptation.getPublishedRevisionId() == null ? null
                : adaptation.getPublishedRevisionId().equals(adaptation.getCurrentRevisionId()) ? current
                : find(adaptation.getPublishedRevisionId());
        List<AdaptationRevision> pending = revisions.findPending(adaptation.getId());
        AdaptationGeneration last = generations.findLatest(adaptation.getId()).orElse(null);
        boolean generating = last != null && last.getStatus().active();
        // La ultima generacion fallo y no hay nada mas reciente que revisar.
        boolean lastFailed = last != null && last.getStatus() == GenerationStatus.FAILED
                && (current == null || last.getCreatedAt().isAfter(current.getUpdatedAt()));
        boolean publishedIsCurrent = published != null && published == current;
        AdaptationStatus status = AdaptationStatus.of(generating, !pending.isEmpty(), lastFailed, current,
                publishedIsCurrent, chapterVersion);
        return new AdaptationOverview(adaptation, status, chapterVersion, current, published, pending, last);
    }

    private AdaptationRevision find(UUID id) {
        return id == null ? null : revisions.findById(id).orElse(null);
    }
}

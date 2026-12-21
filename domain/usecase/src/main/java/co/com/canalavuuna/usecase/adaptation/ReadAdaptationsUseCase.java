package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;
import co.com.canalavuuna.model.adaptation.PublishedAdaptation;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationRevisionRepository;
import co.com.canalavuuna.model.adaptation.gateways.ChapterAdaptationRepository;
import co.com.canalavuuna.model.story.Chapter;

import java.util.ArrayList;
import java.util.List;

/**
 * Lectura publica de las adaptaciones. Solo existe lo publicado: un borrador, una propuesta o una version aprobada sin
 * publicar nunca se muestra, y un idioma sin adaptacion publicada no aparece como disponible. Quien llama ya comprobo
 * que el capitulo original esta publicado (ReadStoriesUseCase).
 */
public class ReadAdaptationsUseCase {

    private final ChapterAdaptationRepository adaptations;
    private final AdaptationRevisionRepository revisions;

    public ReadAdaptationsUseCase(ChapterAdaptationRepository adaptations, AdaptationRevisionRepository revisions) {
        this.adaptations = adaptations;
        this.revisions = revisions;
    }

    /** Idiomas en los que se puede leer el capitulo: el original y los publicados. */
    public List<String> availableLocales(Chapter chapter) {
        List<String> locales = new ArrayList<>(List.of(AdaptationLocale.SOURCE));
        adaptations.findByChapter(chapter.getId()).stream()
                .filter(ChapterAdaptation::isPublished)
                .map(ChapterAdaptation::getTargetLocale)
                .sorted()
                .forEach(locales::add);
        return locales;
    }

    public PublishedAdaptation published(Chapter chapter, String locale) {
        String target;
        try {
            target = AdaptationLocale.target(locale);
        } catch (AdaptationException e) {
            throw AdaptationException.notAvailable();
        }
        ChapterAdaptation adaptation = adaptations.findByChapterAndLocale(chapter.getId(), target)
                .filter(ChapterAdaptation::isPublished)
                .orElseThrow(AdaptationException::notAvailable);
        AdaptationRevision revision = revisions.findById(adaptation.getPublishedRevisionId())
                .orElseThrow(AdaptationException::notAvailable);
        return new PublishedAdaptation(target, revision.getTitle(), revision.getContent(), revision.getWordCount(),
                revision.getSourceVersion(), revision.isBehind(chapter.getVersion()), adaptation.getPublishedAt(),
                revision.getUpdatedAt());
    }
}

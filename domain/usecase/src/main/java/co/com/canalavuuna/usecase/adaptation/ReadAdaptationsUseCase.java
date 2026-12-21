package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;
import co.com.canalavuuna.model.adaptation.ContentLocalization;
import co.com.canalavuuna.model.adaptation.MetadataAdaptation;
import co.com.canalavuuna.model.adaptation.MetadataKind;
import co.com.canalavuuna.model.adaptation.MetadataText;
import co.com.canalavuuna.model.adaptation.PublishedAdaptation;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationRevisionRepository;
import co.com.canalavuuna.model.adaptation.gateways.ChapterAdaptationRepository;
import co.com.canalavuuna.model.adaptation.gateways.MetadataAdaptationRepository;
import co.com.canalavuuna.model.story.Chapter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Lectura publica de las adaptaciones. Solo existe lo publicado: un borrador, una propuesta o una version aprobada sin
 * publicar nunca se muestra, y un idioma sin adaptacion publicada no aparece como disponible. Quien llama ya comprobo
 * que el capitulo original esta publicado (ReadStoriesUseCase).
 */
public class ReadAdaptationsUseCase {

    private final ChapterAdaptationRepository adaptations;
    private final AdaptationRevisionRepository revisions;
    private final MetadataAdaptationRepository metadata;

    public ReadAdaptationsUseCase(ChapterAdaptationRepository adaptations, AdaptationRevisionRepository revisions,
                                  MetadataAdaptationRepository metadata) {
        this.adaptations = adaptations;
        this.revisions = revisions;
        this.metadata = metadata;
    }

    /**
     * Idioma de destino admitido que se pidio, o vacio si se pidio el original, nada o un idioma no admitido (en todos
     * esos casos se muestra el original: nunca un error por el idioma).
     */
    public static Optional<String> requestedTarget(String locale) {
        if (locale == null || locale.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(AdaptationLocale.target(locale));
        } catch (AdaptationException e) {
            return Optional.empty();
        }
    }

    /**
     * Traducciones publicadas de los textos de una pagina publica: titulos y descripciones de esos relatos y libros, y
     * titulos de esos capitulos. Lo que falte se muestra en español ({@link ContentLocalization}).
     */
    public ContentLocalization localization(String locale, Collection<UUID> storyIds, Collection<UUID> bookIds,
                                            Collection<UUID> chapterIds) {
        Optional<String> target = requestedTarget(locale);
        if (target.isEmpty()) {
            return ContentLocalization.source();
        }
        String code = target.get();
        return new ContentLocalization(code, published(MetadataKind.STORY, storyIds, code),
                published(MetadataKind.BOOK, bookIds, code), chapterTitles(chapterIds, code));
    }

    private Map<UUID, MetadataText> published(MetadataKind kind, Collection<UUID> ids, String locale) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return metadata.findByEntities(kind, ids, locale).stream().filter(MetadataAdaptation::isPublished)
                .collect(Collectors.toMap(MetadataAdaptation::getEntityId, MetadataAdaptation::getPublished));
    }

    private Map<UUID, String> chapterTitles(Collection<UUID> chapterIds, String locale) {
        if (chapterIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, UUID> chapterByRevision = new HashMap<>();
        adaptations.findByChapters(chapterIds, locale).stream().filter(ChapterAdaptation::isPublished)
                .forEach(a -> chapterByRevision.put(a.getPublishedRevisionId(), a.getChapterId()));
        if (chapterByRevision.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> titles = new HashMap<>();
        revisions.findTitles(chapterByRevision.keySet())
                .forEach((revisionId, title) -> titles.put(chapterByRevision.get(revisionId), title));
        return titles;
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

    /** La adaptacion publicada a ese idioma, si la hay (si no, se lee el original). */
    public Optional<PublishedAdaptation> findPublished(Chapter chapter, String locale) {
        try {
            return Optional.of(published(chapter, locale));
        } catch (AdaptationException e) {
            return Optional.empty();
        }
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

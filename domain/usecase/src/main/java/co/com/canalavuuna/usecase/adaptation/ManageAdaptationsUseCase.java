package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.AdaptationOverview;
import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;
import co.com.canalavuuna.model.adaptation.RevisionOrigin;
import co.com.canalavuuna.model.adaptation.SourceSnapshot;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationGenerationRepository;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationRevisionRepository;
import co.com.canalavuuna.model.adaptation.gateways.ChapterAdaptationRepository;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.exceptions.ChapterNotFoundException;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Revision editorial de las adaptaciones desde el panel: consultar, editar propuestas, crear borradores manuales,
 * aprobar, descartar, publicar y retirar. Nada de esto toca el capitulo original. Cada escritura es condicional
 * ({@code editVersion} de la propuesta, {@code lockVersion} de la adaptacion): si otro administrador (o una
 * generacion) cambio algo despues de abrirlo, responde 409 y no guarda nada.
 */
public class ManageAdaptationsUseCase {

    private final ChapterAdaptationRepository adaptations;
    private final AdaptationRevisionRepository revisions;
    private final AdaptationGenerationRepository generations;
    private final ChapterRepository chapters;
    private final IdGenerator idGenerator;
    private final Clock clock;
    private final AdaptationViews views;

    public ManageAdaptationsUseCase(ChapterAdaptationRepository adaptations, AdaptationRevisionRepository revisions,
                                    AdaptationGenerationRepository generations, ChapterRepository chapters,
                                    IdGenerator idGenerator, Clock clock) {
        this.adaptations = adaptations;
        this.revisions = revisions;
        this.generations = generations;
        this.chapters = chapters;
        this.idGenerator = idGenerator;
        this.clock = clock;
        this.views = new AdaptationViews(revisions, generations);
    }

    /** Adaptaciones existentes de un capitulo (una por idioma), con su estado frente al original actual. */
    public List<AdaptationOverview> forChapter(UUID chapterId) {
        Chapter chapter = chapter(chapterId);
        return adaptations.findByChapter(chapterId).stream()
                .map(a -> views.overview(a, chapter.getVersion())).toList();
    }

    public AdaptationOverview overview(UUID adaptationId) {
        ChapterAdaptation adaptation = adaptation(adaptationId);
        return views.overview(adaptation, chapter(adaptation.getChapterId()).getVersion());
    }

    /** El original actual de la adaptacion (para la vista bilingue). */
    public Chapter source(UUID adaptationId) {
        return chapter(adaptation(adaptationId).getChapterId());
    }

    public List<AdaptationRevision> history(UUID adaptationId) {
        adaptation(adaptationId);
        return revisions.findByAdaptation(adaptationId);
    }

    public List<AdaptationGeneration> generations(UUID adaptationId) {
        adaptation(adaptationId);
        return generations.findByAdaptation(adaptationId);
    }

    public AdaptationGeneration generation(UUID generationId) {
        return generations.findById(generationId).orElseThrow(AdaptationException::notFound);
    }

    public AdaptationRevision revision(UUID revisionId) {
        return revisions.findById(revisionId).orElseThrow(AdaptationException::notFound);
    }

    /**
     * Borrador manual a partir de una version ({@code baseRevisionId}; null = la vigente o, si no hay ninguna, una
     * copia del original para traducir a mano). Deriva del original ACTUAL: quien lo aprueba revisa el texto frente a
     * el (la vista bilingue lo muestra y el panel señala lo que cambio en español desde la base).
     */
    public AdaptationRevision createDraft(UUID adaptationId, UUID baseRevisionId) {
        ChapterAdaptation adaptation = adaptation(adaptationId);
        Chapter chapter = chapter(adaptation.getChapterId());
        UUID baseId = baseRevisionId != null ? baseRevisionId : adaptation.getCurrentRevisionId();
        AdaptationRevision base = baseId == null ? null : revision(baseId);
        if (base != null && !base.getAdaptationId().equals(adaptationId)) {
            throw AdaptationException.notFound();
        }
        SourceSnapshot source = new SourceSnapshot(chapter.getVersion(), chapter.getTitle(), chapter.getContent());
        String title = base == null ? chapter.getTitle() : base.getTitle();
        String content = base == null ? chapter.getContent() : base.getContent();
        int words = base == null ? chapter.getWordCount() : base.getWordCount();
        return revisions.insert(AdaptationRevision.propose(idGenerator.newId(), adaptationId, source, title, content,
                words, RevisionOrigin.MANUAL, null, base == null ? null : base.getId(), clock.instant()));
    }

    /**
     * Primer borrador manual de un capitulo sin adaptacion (por ejemplo, sin IA configurada): crea la adaptacion si no
     * existe y un borrador con el original para traducirlo a mano.
     */
    public AdaptationRevision createDraftForChapter(UUID chapterId, String targetLocale) {
        String locale = AdaptationLocale.target(targetLocale);
        chapter(chapterId);
        ChapterAdaptation adaptation = adaptations.findByChapterAndLocale(chapterId, locale)
                .orElseGet(() -> adaptations.createIfAbsent(
                        ChapterAdaptation.create(idGenerator.newId(), chapterId, locale, clock.instant())));
        return createDraft(adaptation.getId(), null);
    }

    /** Edicion manual de una propuesta (el texto ya viene validado por quien llama, como en el editor de capitulos). */
    public AdaptationRevision edit(UUID revisionId, int expectedEditVersion, String title, String content,
                                   int wordCount) {
        AdaptationRevision revision = revision(revisionId);
        revision.edit(title, content, wordCount, expectedEditVersion, clock.instant());
        if (!revisions.saveEdit(revision, expectedEditVersion)) {
            throw AdaptationException.conflict();
        }
        return revision(revisionId);
    }

    public AdaptationRevision discard(UUID revisionId, int expectedEditVersion) {
        AdaptationRevision revision = revision(revisionId);
        if (revision.getEditVersion() != expectedEditVersion) {
            throw AdaptationException.conflict();
        }
        revision.discard(clock.instant());
        if (!revisions.saveDiscard(revision, expectedEditVersion)) {
            throw AdaptationException.conflict();
        }
        return revision(revisionId);
    }

    /**
     * Aprueba una propuesta: pasa a ser la version vigente (no se publica). Rechaza una basada en un original mas
     * antiguo que la vigente. Las demas propuestas basadas en un original igual o anterior quedan reemplazadas (siguen
     * en el historial).
     */
    public AdaptationOverview approve(UUID revisionId, int expectedEditVersion, int expectedLock) {
        AdaptationRevision revision = revision(revisionId);
        ChapterAdaptation adaptation = adaptation(revision.getAdaptationId());
        if (adaptation.getLockVersion() != expectedLock || revision.getEditVersion() != expectedEditVersion) {
            throw AdaptationException.conflict();
        }
        AdaptationRevision current = adaptation.getCurrentRevisionId() == null ? null
                : revision(adaptation.getCurrentRevisionId());
        adaptation.approve(revision, current, clock.instant());
        if (!adaptations.approve(adaptation, expectedLock, revision, expectedEditVersion)) {
            throw AdaptationException.conflict();
        }
        return overview(adaptation.getId());
    }

    /** Publica la version vigente (aprobada). La publicacion del español no cambia. */
    public AdaptationOverview publish(UUID adaptationId, int expectedLock) {
        ChapterAdaptation adaptation = lockedAdaptation(adaptationId, expectedLock);
        Instant now = clock.instant();
        adaptation.publish(now);
        save(adaptation, expectedLock);
        return overview(adaptationId);
    }

    public AdaptationOverview unpublish(UUID adaptationId, int expectedLock) {
        ChapterAdaptation adaptation = lockedAdaptation(adaptationId, expectedLock);
        adaptation.unpublish(clock.instant());
        save(adaptation, expectedLock);
        return overview(adaptationId);
    }

    private void save(ChapterAdaptation adaptation, int expectedLock) {
        if (!adaptations.savePublication(adaptation, expectedLock)) {
            throw AdaptationException.conflict();
        }
    }

    private ChapterAdaptation lockedAdaptation(UUID adaptationId, int expectedLock) {
        ChapterAdaptation adaptation = adaptation(adaptationId);
        if (adaptation.getLockVersion() != expectedLock) {
            throw AdaptationException.conflict();
        }
        chapter(adaptation.getChapterId());
        return adaptation;
    }

    private ChapterAdaptation adaptation(UUID id) {
        return adaptations.findById(id).orElseThrow(AdaptationException::notFound);
    }

    private Chapter chapter(UUID id) {
        return chapters.findById(id).orElseThrow(ChapterNotFoundException::new);
    }
}

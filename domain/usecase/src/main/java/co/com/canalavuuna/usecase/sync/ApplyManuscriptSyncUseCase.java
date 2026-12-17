package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.image.StoryImage;
import co.com.canalavuuna.model.image.gateways.ImageStorage;
import co.com.canalavuuna.model.image.gateways.StoryImageRepository;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryText;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;
import co.com.canalavuuna.model.sync.ChapterDraftContent;
import co.com.canalavuuna.model.sync.DetectedSection;
import co.com.canalavuuna.model.sync.ItemKind;
import co.com.canalavuuna.model.sync.ItemStatus;
import co.com.canalavuuna.model.sync.ReportLine;
import co.com.canalavuuna.model.sync.SectionKind;
import co.com.canalavuuna.model.sync.StagedImage;
import co.com.canalavuuna.model.sync.SyncAnalysis;
import co.com.canalavuuna.model.sync.SyncDecision;
import co.com.canalavuuna.model.sync.SyncItem;
import co.com.canalavuuna.model.sync.SyncPlan;
import co.com.canalavuuna.model.sync.SyncReport;
import co.com.canalavuuna.model.sync.SyncSession;
import co.com.canalavuuna.model.sync.SyncStatus;
import co.com.canalavuuna.model.sync.exceptions.SyncException;
import co.com.canalavuuna.model.sync.gateways.SyncPlanWriter;
import co.com.canalavuuna.model.sync.gateways.SyncSessionRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Aplica una sincronizacion analizada. Solo crea libros y capitulos (los capitulos, como borradores, al final de su
 * libro), cambia titulos de libros y titulo, texto y (si se pidio) URL de capitulos. Nunca borra nada ni toca la
 * publicacion, los anuncios o el orden de lo que ya existe.
 *
 * <p>Primero sube las imagenes que falten (fuera de la transaccion: si algo falla despues quedan subidas, sin uso,
 * y se reutilizan al reintentar). Despues escribe todo en una transaccion con el relato bloqueado: si algo cambio
 * desde el analisis, no se aplica nada.</p>
 */
public class ApplyManuscriptSyncUseCase {

    private final SyncSessionRepository sessions;
    private final StoryRepository stories;
    private final BookRepository books;
    private final ChapterRepository chapters;
    private final SyncPlanWriter writer;
    private final ImageStorage storage;
    private final StoryImageRepository storyImages;
    private final IdGenerator ids;
    private final Clock clock;
    private final SyncImages images;

    public ApplyManuscriptSyncUseCase(SyncSessionRepository sessions, StoryRepository stories, BookRepository books,
                                      ChapterRepository chapters, SyncPlanWriter writer, ImageStorage storage,
                                      StoryImageRepository storyImages, IdGenerator ids, Clock clock) {
        this.sessions = sessions;
        this.stories = stories;
        this.books = books;
        this.chapters = chapters;
        this.writer = writer;
        this.storage = storage;
        this.storyImages = storyImages;
        this.ids = ids;
        this.clock = clock;
        this.images = new SyncImages(storage, storyImages);
    }

    public SyncReport apply(UUID sessionId) {
        SyncSession session = sessions.findById(sessionId).orElseThrow(SyncException::notFound);
        Instant now = clock.instant();
        session.requireStatus(SyncStatus.ANALYZED);
        if (session.getExpiresAt().isBefore(now)) {
            throw SyncException.wrongStep("the sync is expired");
        }
        SyncAnalysis analysis = sessions.findAnalysis(sessionId).orElseThrow(SyncException::notFound);
        Map<String, SyncDecision> decisions = new HashMap<>();
        sessions.findDecisions(sessionId).forEach(d -> decisions.put(d.itemKey(), d));
        UUID storyId = session.getStoryId();
        // Primero si el relato cambio: lo que se reviso ya no vale y hay que volver a analizar.
        if (storyId != null && !Objects.equals(writer.currentRevision(storyId), analysis.baseRevision())) {
            throw SyncException.stale("the story changed after the analysis");
        }
        requireResolved(analysis, decisions);

        Map<String, SyncItem> items = new HashMap<>();
        analysis.items().forEach(i -> items.put(i.key(), i));
        List<SyncItem> included = analysis.items().stream().filter(SyncItem::included).toList();
        Set<String> chapterKeys = included.stream().filter(i -> i.kind() == ItemKind.CHAPTER).map(SyncItem::key)
                .collect(Collectors.toSet());
        Map<String, ChapterDraftContent> drafts = new HashMap<>();
        sessions.findDrafts(sessionId, chapterKeys).forEach(d -> drafts.put(d.key(), d));

        SyncPlan.NewStory newStory = null;
        if (storyId == null) {
            storyId = ids.newId();
            List<Story> all = stories.findAllOrdered();
            Set<String> taken = all.stream().map(Story::getSlug).collect(Collectors.toSet());
            String slug = SyncText.uniqueSlug(SyncText.slugify(session.getNewStoryTitle(), StoryText.MAX_SLUG), taken,
                    StoryText.MAX_SLUG);
            int position = all.stream().mapToInt(Story::getPosition).max().orElse(-1) + 1;
            newStory = new SyncPlan.NewStory(session.getNewStoryTitle(), slug, position);
        }

        // Libros
        List<Book> existingBooks = newStory == null ? books.findByStory(storyId) : List.of();
        Set<String> bookSlugs = existingBooks.stream().map(Book::getSlug).collect(Collectors.toCollection(HashSet::new));
        int nextBookPosition = existingBooks.stream().mapToInt(Book::getPosition).max().orElse(-1) + 1;
        Map<String, DetectedSection> sections = new HashMap<>();
        analysis.outline().sections().forEach(s -> sections.put(s.key(), s));
        Map<String, UUID> bookIds = new HashMap<>();
        List<SyncPlan.BookCreation> newBooks = new ArrayList<>();
        List<SyncPlan.BookRename> renamed = new ArrayList<>();
        for (SyncItem item : analysis.items()) {
            if (item.kind() != ItemKind.BOOK || item.status() == ItemStatus.ABSENT) {
                continue;
            }
            if (item.targetId() != null) {
                bookIds.put(item.key(), item.targetId());
            }
            if (!item.included()) {
                continue;
            }
            if (item.status() == ItemStatus.NEW) {
                DetectedSection section = sections.get(item.key());
                String title = bookTitle(section);
                String slug = SyncText.uniqueSlug(SyncText.slugify(title, StoryText.MAX_SLUG), bookSlugs,
                        StoryText.MAX_SLUG);
                bookSlugs.add(slug);
                UUID id = ids.newId();
                bookIds.put(item.key(), id);
                newBooks.add(new SyncPlan.BookCreation(id, section.kind().bookKind(), title, slug,
                        nextBookPosition++));
            } else if (item.status() == ItemStatus.MODIFIED) {
                renamed.add(new SyncPlan.BookRename(item.targetId(), item.targetUpdatedAt(), item.title()));
            }
        }

        // Capitulos
        Map<UUID, List<ChapterSummary>> bookChapters = new HashMap<>();
        Map<UUID, Set<String>> chapterSlugs = new HashMap<>();
        Map<UUID, Integer> nextPosition = new HashMap<>();
        List<SyncPlan.ChapterCreation> newChapters = new ArrayList<>();
        List<SyncPlan.ChapterUpdate> updated = new ArrayList<>();
        Set<String> usedImages = new HashSet<>();
        for (SyncItem item : included) {
            if (item.kind() != ItemKind.CHAPTER) {
                continue;
            }
            ChapterDraftContent draft = drafts.get(item.key());
            if (draft == null || draft.content() == null) {
                throw SyncException.unresolved("missing text for " + item.key());
            }
            if (item.status() == ItemStatus.NEW) {
                UUID bookId = bookIds.get(item.parentKey());
                if (bookId == null) {
                    throw SyncException.unresolved("the book of " + item.key() + " is not included");
                }
                Set<String> slugs = slugs(bookId, bookChapters, chapterSlugs);
                String slug = SyncText.uniqueSlug(SyncText.slugify(draft.title(), StoryText.MAX_SLUG), slugs,
                        StoryText.MAX_SLUG);
                slugs.add(slug);
                int position = nextPosition.computeIfAbsent(bookId, id -> summaries(id, bookChapters).stream()
                        .mapToInt(ChapterSummary::position).max().orElse(-1) + 1);
                nextPosition.put(bookId, position + 1);
                newChapters.add(new SyncPlan.ChapterCreation(ids.newId(), bookId, draft.title(), slug,
                        draft.content(), draft.wordCount(), position));
            } else if (item.status() == ItemStatus.MODIFIED) {
                ChapterSummary current = summaries(item.targetBookId(), bookChapters).stream()
                        .filter(c -> c.id().equals(item.targetId())).findFirst()
                        .orElseThrow(() -> SyncException.stale("a chapter was moved or deleted"));
                String slug = current.slug();
                if (item.updateSlug()) {
                    Set<String> slugs = slugs(item.targetBookId(), bookChapters, chapterSlugs);
                    slugs.remove(current.slug());
                    slug = SyncText.uniqueSlug(SyncText.slugify(draft.title(), StoryText.MAX_SLUG), slugs,
                            StoryText.MAX_SLUG);
                    slugs.add(slug);
                }
                updated.add(new SyncPlan.ChapterUpdate(item.targetId(), item.targetVersion(), draft.title(), slug,
                        draft.content(), draft.wordCount()));
            } else {
                continue;
            }
            usedImages.addAll(draft.images());
        }

        SyncPlan plan = new SyncPlan(storyId, newStory, analysis.baseRevision(), newBooks, renamed, newChapters,
                updated, now);
        if (plan.isEmpty()) {
            throw SyncException.unresolved("there is nothing to apply");
        }
        int uploaded = uploadImages(sessionId, usedImages, now);
        writer.apply(plan);

        SyncReport report = report(storyId, newStory != null, analysis, plan, decisions, uploaded, now);
        sessions.saveReport(sessionId, report);
        session.markApplied(now);
        sessions.save(session);
        sessions.purgeData(sessionId);
        return report;
    }

    /**
     * No se aplica con errores en el documento, ni con conflictos que el administrador no resolvio (emparejar, crear
     * como nuevo o excluir de forma explicita), ni con elementos incluidos que tengan errores.
     */
    private static void requireResolved(SyncAnalysis analysis, Map<String, SyncDecision> decisions) {
        if (SyncComparer.hasErrors(analysis.outline())) {
            throw SyncException.unresolved("the document structure has errors");
        }
        for (SyncItem item : analysis.items()) {
            if (item.status() == ItemStatus.CONFLICT) {
                SyncDecision decision = decisions.get(item.key());
                if (item.included() || decision == null || !Boolean.FALSE.equals(decision.include())) {
                    throw SyncException.unresolved("unresolved conflict " + item.key());
                }
            }
            if (item.included() && item.hasErrors()) {
                throw SyncException.unresolved("item with errors " + item.key());
            }
        }
    }

    private static String bookTitle(DetectedSection section) {
        if (section.title() != null && !section.title().isBlank()) {
            return section.title();
        }
        if (section.kind() == SectionKind.PROLOGUE) {
            return "Prólogo";
        }
        if (section.kind() == SectionKind.EPILOGUE) {
            return "Epílogo";
        }
        return section.number() == null ? "Libro" : "Libro " + section.number();
    }

    private List<ChapterSummary> summaries(UUID bookId, Map<UUID, List<ChapterSummary>> cache) {
        return cache.computeIfAbsent(bookId, chapters::findSummariesByBook);
    }

    private Set<String> slugs(UUID bookId, Map<UUID, List<ChapterSummary>> cache, Map<UUID, Set<String>> slugs) {
        return slugs.computeIfAbsent(bookId, id -> summaries(id, cache).stream().map(ChapterSummary::slug)
                .collect(Collectors.toCollection(HashSet::new)));
    }

    /** Sube las imagenes del documento que usan los capitulos aplicados y aun no estan en el almacenamiento. */
    private int uploadImages(UUID sessionId, Set<String> usedUrls, Instant now) {
        if (usedUrls.isEmpty()) {
            return 0;
        }
        int uploaded = 0;
        for (SyncImages.Planned image : images.plan(sessions.imageTypes(sessionId)).values()) {
            if (image.uploaded() || !usedUrls.contains(image.url())) {
                continue;
            }
            StagedImage staged = sessions.findImage(sessionId, image.sha256())
                    .orElseThrow(() -> SyncException.invalidImage("missing image " + image.sha256()));
            String url = storage.storeIfAbsent(image.path(), staged.data(), staged.contentType());
            if (!url.equals(image.url())) {
                throw new IllegalStateException("unexpected image address");
            }
            storyImages.saveIfAbsent(new StoryImage(ids.newId(), image.path(), url, staged.contentType(),
                    staged.data().length, now, image.sha256()));
            uploaded++;
        }
        return uploaded;
    }

    private static SyncReport report(UUID storyId, boolean storyCreated, SyncAnalysis analysis, SyncPlan plan,
                                     Map<String, SyncDecision> decisions, int uploaded, Instant now) {
        List<ReportLine> lines = new ArrayList<>();
        int unchanged = 0;
        int excluded = 0;
        int absent = 0;
        for (SyncItem item : analysis.items()) {
            String action;
            if (item.status() == ItemStatus.ABSENT) {
                action = "ABSENT";
                absent++;
            } else if (item.status() == ItemStatus.UNCHANGED) {
                action = "UNCHANGED";
                unchanged++;
            } else if (!item.included()) {
                action = "EXCLUDED";
                excluded++;
            } else if (item.status() == ItemStatus.NEW) {
                action = "CREATED";
            } else {
                action = item.kind() == ItemKind.BOOK ? "RENAMED" : "UPDATED";
            }
            String detail = decisions.containsKey(item.key()) ? "ADMIN_DECISION" : null;
            lines.add(new ReportLine(item.key(), item.kind(), action, item.title(), item.targetId(), detail));
        }
        return new SyncReport(storyId, storyCreated, plan.newBooks().size(), plan.renamedBooks().size(),
                plan.newChapters().size(), plan.updatedChapters().size(), unchanged, excluded, absent, uploaded, lines,
                now);
    }
}

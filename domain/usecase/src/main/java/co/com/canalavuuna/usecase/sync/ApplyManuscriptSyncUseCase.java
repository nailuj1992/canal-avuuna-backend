package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryText;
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
 * publicacion o los anuncios. El orden de lo que ya existe solo cambia si el administrador acepto el orden del
 * documento; entonces lo nuevo tambien va en su lugar del documento en vez de al final.
 *
 * <p>Primero sube las imagenes que falten (fuera de la transaccion: si algo falla despues quedan subidas, sin uso,
 * y se reutilizan al reintentar). Despues escribe los cambios en una sola transaccion con el relato bloqueado: si algo cambio
 * desde el analisis, no se aplica nada.</p>
 */
public class ApplyManuscriptSyncUseCase {

    private final SyncSessionRepository sessions;
    private final StoryRepository stories;
    private final SyncPlanWriter writer;
    private final IdGenerator ids;
    private final Clock clock;
    private final SyncImages images;
    private final SyncComparer comparer;

    public ApplyManuscriptSyncUseCase(SyncSessionRepository sessions, StoryRepository stories, SyncPlanWriter writer,
                                      IdGenerator ids, Clock clock, SyncImages images, SyncComparer comparer) {
        this.sessions = sessions;
        this.stories = stories;
        this.writer = writer;
        this.ids = ids;
        this.clock = clock;
        this.images = images;
        this.comparer = comparer;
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

        List<SyncItem> included = analysis.items().stream().filter(SyncItem::included).toList();
        Set<String> chapterKeys = included.stream().filter(i -> i.kind() == ItemKind.CHAPTER).map(SyncItem::key)
                .collect(Collectors.toSet());
        Map<String, ChapterDraftContent> drafts = new HashMap<>();
        sessions.findDrafts(sessionId, chapterKeys).forEach(d -> drafts.put(d.key(), d));

        SyncPlan.NewStory newStory = storyId == null ? newStory(session.getNewStoryTitle()) : null;
        if (storyId == null) {
            storyId = ids.newId();
        }
        List<Book> storyBooks = newStory == null ? comparer.books(storyId) : List.of();
        BookPlan books = planBooks(analysis, storyBooks);
        ChapterPlanner chapters = new ChapterPlanner(books.ids());
        included.stream().filter(item -> item.kind() == ItemKind.CHAPTER)
                .forEach(item -> chapters.add(item, drafts.get(item.key())));

        Map<String, UUID> createdIds = new HashMap<>(chapters.createdIds);
        Set<UUID> newBookIds = books.created().stream().map(SyncPlan.BookCreation::id).collect(Collectors.toSet());
        books.ids().forEach((key, id) -> {
            if (newBookIds.contains(id)) {
                createdIds.put(key, id);
            }
        });
        ReorderPlanner order = new ReorderPlanner(createdIds, books.created(), chapters.created,
                chapters::summaries);
        if (session.isApplyOrder()) {
            order.apply(analysis.reorder(), storyId, storyBooks);
        }
        SyncPlan plan = new SyncPlan(storyId, newStory, analysis.baseRevision(), order.books(), books.renamed(),
                order.chapters(), chapters.updated, order.moves(), now);
        if (plan.isEmpty()) {
            throw SyncException.unresolved("there is nothing to apply");
        }
        int uploaded = uploadImages(sessionId, chapters.usedImages, now);
        writer.apply(plan);

        Outcome outcome = new Outcome(storyId, newStory != null, plan, createdIds, order.movedIds(), uploaded, now);
        SyncReport report = report(analysis, decisions, outcome);
        sessions.saveReport(sessionId, report);
        session.markApplied(now);
        sessions.save(session);
        sessions.purgeData(sessionId);
        return report;
    }

    private SyncPlan.NewStory newStory(String title) {
        List<Story> all = stories.findAllOrdered();
        Set<String> taken = all.stream().map(Story::getSlug).collect(Collectors.toSet());
        String slug = SyncText.uniqueSlug(SyncText.slugify(title, StoryText.MAX_SLUG), taken, StoryText.MAX_SLUG);
        int position = all.stream().mapToInt(Story::getPosition).max().orElse(-1) + 1;
        return new SyncPlan.NewStory(title, slug, position);
    }

    /** Libros a crear o renombrar, y el id de cada libro del documento que tiene pareja o se crea. */
    private record BookPlan(Map<String, UUID> ids, List<SyncPlan.BookCreation> created,
                            List<SyncPlan.BookRename> renamed) {
    }

    private BookPlan planBooks(SyncAnalysis analysis, List<Book> existingBooks) {
        Set<String> bookSlugs = existingBooks.stream().map(Book::getSlug).collect(Collectors.toCollection(HashSet::new));
        int nextPosition = existingBooks.stream().mapToInt(Book::getPosition).max().orElse(-1) + 1;
        Map<String, DetectedSection> sections = new HashMap<>();
        analysis.outline().sections().forEach(section -> sections.put(section.key(), section));
        BookPlan plan = new BookPlan(new HashMap<>(), new ArrayList<>(), new ArrayList<>());
        List<SyncItem> bookItems = analysis.items().stream()
                .filter(item -> item.kind() == ItemKind.BOOK && item.status() != ItemStatus.ABSENT).toList();
        for (SyncItem item : bookItems) {
            if (item.targetId() != null) {
                plan.ids().put(item.key(), item.targetId());
            }
            if (item.included() && item.status() == ItemStatus.NEW) {
                DetectedSection section = sections.get(item.key());
                String title = bookTitle(section);
                String slug = SyncText.uniqueSlug(SyncText.slugify(title, StoryText.MAX_SLUG), bookSlugs,
                        StoryText.MAX_SLUG);
                bookSlugs.add(slug);
                UUID id = ids.newId();
                plan.ids().put(item.key(), id);
                plan.created().add(new SyncPlan.BookCreation(id, section.kind().bookKind(), title, slug,
                        nextPosition++));
            } else if (item.included() && item.status() == ItemStatus.MODIFIED) {
                plan.renamed().add(new SyncPlan.BookRename(item.targetId(), item.targetUpdatedAt(), item.title()));
            }
        }
        return plan;
    }

    /** Capitulos a crear (al final de su libro) o actualizar, con URLs unicas dentro de cada libro. */
    private final class ChapterPlanner {
        final Map<String, UUID> bookIds;
        final Map<UUID, List<ChapterSummary>> bookChapters = new HashMap<>();
        final Map<UUID, Set<String>> chapterSlugs = new HashMap<>();
        final Map<UUID, Integer> nextPosition = new HashMap<>();
        final List<SyncPlan.ChapterCreation> created = new ArrayList<>();
        final List<SyncPlan.ChapterUpdate> updated = new ArrayList<>();
        final Set<String> usedImages = new HashSet<>();
        final Map<String, UUID> createdIds = new HashMap<>();

        ChapterPlanner(Map<String, UUID> bookIds) {
            this.bookIds = bookIds;
        }

        void add(SyncItem item, ChapterDraftContent draft) {
            if (item.status() != ItemStatus.NEW && item.status() != ItemStatus.MODIFIED) {
                return;
            }
            if (draft == null || draft.content() == null) {
                throw SyncException.unresolved("missing text for " + item.key());
            }
            if (item.status() == ItemStatus.NEW) {
                create(item, draft);
            } else {
                update(item, draft);
            }
            usedImages.addAll(draft.images());
        }

        private void create(SyncItem item, ChapterDraftContent draft) {
            UUID bookId = bookIds.get(item.parentKey());
            if (bookId == null) {
                throw SyncException.unresolved("the book of " + item.key() + " is not included");
            }
            Set<String> slugs = slugs(bookId);
            String slug = SyncText.uniqueSlug(SyncText.slugify(draft.title(), StoryText.MAX_SLUG), slugs,
                    StoryText.MAX_SLUG);
            slugs.add(slug);
            int position = nextPosition.computeIfAbsent(bookId, id -> summaries(id).stream()
                    .mapToInt(ChapterSummary::position).max().orElse(-1) + 1);
            nextPosition.put(bookId, position + 1);
            UUID id = ids.newId();
            createdIds.put(item.key(), id);
            created.add(new SyncPlan.ChapterCreation(id, bookId, draft.title(), slug, draft.content(),
                    draft.wordCount(), position));
        }

        private void update(SyncItem item, ChapterDraftContent draft) {
            ChapterSummary current = summaries(item.targetBookId()).stream()
                    .filter(c -> c.id().equals(item.targetId())).findFirst()
                    .orElseThrow(() -> SyncException.stale("a chapter was moved or deleted"));
            String slug = current.slug();
            if (item.updateSlug()) {
                Set<String> slugs = slugs(item.targetBookId());
                slugs.remove(current.slug());
                slug = SyncText.uniqueSlug(SyncText.slugify(draft.title(), StoryText.MAX_SLUG), slugs,
                        StoryText.MAX_SLUG);
                slugs.add(slug);
            }
            updated.add(new SyncPlan.ChapterUpdate(item.targetId(), item.targetVersion(), draft.title(), slug,
                    draft.content(), draft.wordCount()));
        }

        List<ChapterSummary> summaries(UUID bookId) {
            return bookChapters.computeIfAbsent(bookId, comparer::chapterSummaries);
        }

        private Set<String> slugs(UUID bookId) {
            return chapterSlugs.computeIfAbsent(bookId, id -> summaries(id).stream().map(ChapterSummary::slug)
                    .collect(Collectors.toCollection(HashSet::new)));
        }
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

    /** Sube las imagenes del documento que usan los capitulos aplicados y aun no estan en el almacenamiento. */
    private int uploadImages(UUID sessionId, Set<String> usedUrls, Instant now) {
        if (usedUrls.isEmpty()) {
            return 0;
        }
        List<SyncImages.Planned> pending = images.plan(sessions.imageTypes(sessionId)).values().stream()
                .filter(image -> !image.uploaded() && usedUrls.contains(image.url())).toList();
        for (SyncImages.Planned image : pending) {
            StagedImage staged = sessions.findImage(sessionId, image.sha256())
                    .orElseThrow(() -> SyncException.invalidImage("missing image " + image.sha256()));
            images.upload(image, staged, now);
        }
        return pending.size();
    }

    /** Lo que se escribio, para el informe. */
    private record Outcome(UUID storyId, boolean storyCreated, SyncPlan plan, Map<String, UUID> createdIds,
                           Set<UUID> moved, int uploaded, Instant now) {
    }

    private static SyncReport report(SyncAnalysis analysis, Map<String, SyncDecision> decisions, Outcome outcome) {
        Map<String, Integer> headings = new HashMap<>();
        analysis.outline().sections().forEach(section -> section.chapters().stream()
                .filter(c -> c.headingSeq() != null).forEach(c -> headings.put(c.key(), c.headingSeq())));
        List<ReportLine> lines = new ArrayList<>();
        int unchanged = 0;
        int excluded = 0;
        int absent = 0;
        for (SyncItem item : analysis.items()) {
            String action = action(item);
            switch (action) {
                case "ABSENT" -> absent++;
                case "UNCHANGED" -> unchanged++;
                case "EXCLUDED" -> excluded++;
                default -> {
                    // Creado, actualizado o renombrado: lo cuenta el plan.
                }
            }
            UUID target = item.targetId() != null ? item.targetId() : outcome.createdIds().get(item.key());
            String detail = decisions.containsKey(item.key()) ? "ADMIN_DECISION" : null;
            lines.add(new ReportLine(item.key(), item.kind(), action, item.title(), target, detail,
                    target != null && outcome.moved().contains(target), headings.get(item.key())));
        }
        SyncPlan plan = outcome.plan();
        return new SyncReport(outcome.storyId(), outcome.storyCreated(), plan.newBooks().size(),
                plan.renamedBooks().size(), plan.newChapters().size(), plan.updatedChapters().size(), unchanged,
                excluded, absent, outcome.uploaded(), lines, outcome.now(), plan.moves().books().size(),
                plan.moves().chapters().size());
    }

    private static String action(SyncItem item) {
        if (item.status() == ItemStatus.ABSENT) {
            return "ABSENT";
        }
        if (item.status() == ItemStatus.UNCHANGED) {
            return "UNCHANGED";
        }
        if (!item.included()) {
            return "EXCLUDED";
        }
        if (item.status() == ItemStatus.NEW) {
            return "CREATED";
        }
        return item.kind() == ItemKind.BOOK ? "RENAMED" : "UPDATED";
    }
}

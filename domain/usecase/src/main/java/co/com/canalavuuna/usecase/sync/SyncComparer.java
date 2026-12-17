package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.BookOrder;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.sync.ChapterDraftContent;
import co.com.canalavuuna.model.sync.ContentFacts;
import co.com.canalavuuna.model.sync.DetectedChapter;
import co.com.canalavuuna.model.sync.DetectedOutline;
import co.com.canalavuuna.model.sync.DetectedSection;
import co.com.canalavuuna.model.sync.NoticeLevel;
import co.com.canalavuuna.model.sync.OrderChange;
import co.com.canalavuuna.model.sync.SyncAnalysis;
import co.com.canalavuuna.model.sync.SyncDecision;
import co.com.canalavuuna.model.sync.SyncNotice;
import co.com.canalavuuna.model.sync.SyncSettings;
import co.com.canalavuuna.model.sync.SyncSummary;
import co.com.canalavuuna.model.sync.gateways.RichTextCodec;
import co.com.canalavuuna.model.sync.gateways.SyncPlanWriter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Compara el documento ya convertido (sus capitulos guardados en la sesion) con el estado actual del relato. La
 * revision del relato se lee antes que sus libros y capitulos: si algo cambia entre medias, al aplicar no coincidira y
 * no se aplicara nada.
 */
public final class SyncComparer {

    private final BookRepository books;
    private final ChapterRepository chapters;
    private final RichTextCodec codec;
    private final SyncPlanWriter writer;
    private final Reconciler reconciler;

    public SyncComparer(BookRepository books, ChapterRepository chapters, RichTextCodec codec, SyncPlanWriter writer,
                        SyncSettings settings) {
        this.books = books;
        this.chapters = chapters;
        this.codec = codec;
        this.writer = writer;
        this.reconciler = new Reconciler(settings.matching());
    }

    /** Libros actuales del relato (para planear lo que se crea). */
    List<Book> books(UUID storyId) {
        return books.findByStory(storyId);
    }

    /** Capitulos actuales de un libro, sin su texto. */
    List<co.com.canalavuuna.model.story.ChapterSummary> chapterSummaries(UUID bookId) {
        return chapters.findSummariesByBook(bookId);
    }

    SyncAnalysis compare(UUID storyId, DetectedOutline outline, List<ChapterDraftContent> drafts,
                         List<SyncDecision> decisions, Instant now) {
        Long revision = storyId == null ? null : writer.currentRevision(storyId);
        List<Reconciler.WebBook> web = storyId == null ? List.of() : web(storyId, now);
        List<Reconciler.DocBook> doc = doc(outline, drafts);
        Map<String, SyncDecision> byKey = new HashMap<>();
        decisions.forEach(d -> byKey.put(d.itemKey(), d));
        Reconciler.Result result = reconciler.reconcile(doc, web, byKey);
        List<OrderChange> reorder = OrderProposer.propose(doc, web, result.items());
        List<SyncNotice> notices = new ArrayList<>(outline.notices());
        if (!reorder.isEmpty()) {
            notices.add(SyncNotice.info("ORDER_DIFFERS", null));
        }
        return new SyncAnalysis(storyId, revision, outline, result.items(),
                SyncSummary.of(outline, result.items()), !reorder.isEmpty(), notices, now, reorder);
    }

    static boolean hasErrors(DetectedOutline outline) {
        return outline.notices().stream().anyMatch(n -> n.level() == NoticeLevel.ERROR)
                || outline.sections().stream().anyMatch(s -> s.notices().stream()
                .anyMatch(n -> n.level() == NoticeLevel.ERROR));
    }

    private static List<Reconciler.DocBook> doc(DetectedOutline outline, List<ChapterDraftContent> drafts) {
        Map<String, ChapterDraftContent> byKey = new HashMap<>();
        drafts.forEach(d -> byKey.put(d.key(), d));
        List<Reconciler.DocBook> result = new ArrayList<>();
        for (DetectedSection section : outline.sections()) {
            List<Reconciler.DocChapter> docChapters = new ArrayList<>();
            for (DetectedChapter chapter : section.chapters()) {
                ChapterDraftContent draft = byKey.get(chapter.key());
                List<SyncNotice> notices = new ArrayList<>(chapter.notices());
                if (draft == null) {
                    // No deberia pasar: el capitulo se detecto pero su texto no se guardo.
                    notices.add(SyncNotice.error("CONTENT_MISSING", null));
                    draft = new ChapterDraftContent(chapter.key(), chapter.title(), 0, null, "", "", List.of());
                }
                int number = chapter.declaredNumber() != null ? chapter.declaredNumber() : chapter.ordinal();
                docChapters.add(new Reconciler.DocChapter(chapter.key(), chapter.ordinal(), number, chapter.title(),
                        chapter.anchor(), draft.wordCount(), draft.contentHash(), new HashSet<>(draft.images()),
                        TextFingerprint.of(draft.plainText()), notices));
            }
            result.add(new Reconciler.DocBook(section.key(), section.kind(), section.number(), section.title(),
                    docChapters, section.notices()));
        }
        return result;
    }

    private List<Reconciler.WebBook> web(UUID storyId, Instant now) {
        List<Book> storyBooks = new ArrayList<>(books.findByStory(storyId));
        storyBooks.sort(BookOrder.READING);
        List<Reconciler.WebBook> result = new ArrayList<>();
        int number = 0;
        for (Book book : storyBooks) {
            int bookNumber = book.getKind() == BookKind.BOOK ? ++number : 0;
            List<Chapter> bookChapters = new ArrayList<>(chapters.findByBook(book.getId()));
            bookChapters.sort(Comparator.comparingInt(Chapter::getPosition));
            List<Reconciler.WebChapter> webChapters = new ArrayList<>();
            int position = 0;
            for (Chapter chapter : bookChapters) {
                ContentFacts facts = codec.inspect(chapter.getContent());
                webChapters.add(new Reconciler.WebChapter(chapter.getId(), book.getId(), chapter.getTitle(),
                        chapter.getSlug(), ++position, chapter.getVersion(), chapter.statusAt(now).name(),
                        facts.wordCount(), Hashes.sha256(facts.canonical()), facts.imageSources(),
                        TextFingerprint.of(facts.plainText())));
            }
            result.add(new Reconciler.WebBook(book.getId(), book.getKind(), bookNumber, book.getTitle(),
                    book.getUpdatedAt(), webChapters));
        }
        return result;
    }

    /** Une los avisos de la conversion a los capitulos del esquema detectado. */
    static DetectedOutline withChapterNotices(DetectedOutline outline, Map<String, List<SyncNotice>> extra) {
        List<DetectedSection> sections = new ArrayList<>();
        for (DetectedSection section : outline.sections()) {
            List<DetectedChapter> list = new ArrayList<>();
            for (DetectedChapter c : section.chapters()) {
                List<SyncNotice> more = extra.get(c.key());
                if (more == null || more.isEmpty()) {
                    list.add(c);
                } else {
                    List<SyncNotice> notices = new ArrayList<>(c.notices());
                    notices.addAll(more);
                    list.add(new DetectedChapter(c.key(), c.ordinal(), c.declaredNumber(), c.title(), c.headingSeq(),
                            c.fromSeq(), c.toSeq(), c.anchor(), c.confidence(), notices));
                }
            }
            sections.add(new DetectedSection(section.key(), section.kind(), section.number(), section.title(),
                    section.headingSeq(), list, section.notices()));
        }
        return new DetectedOutline(sections, outline.doubtful(), outline.notices());
    }

    static Map<String, DetectedChapter> chaptersByKey(DetectedOutline outline) {
        Map<String, DetectedChapter> result = new LinkedHashMap<>();
        outline.sections().forEach(s -> s.chapters().forEach(c -> result.put(c.key(), c)));
        return result;
    }
}

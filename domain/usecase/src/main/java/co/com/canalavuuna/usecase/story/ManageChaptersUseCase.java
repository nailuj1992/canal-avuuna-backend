package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterDraft;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.exceptions.BookNotFoundException;
import co.com.canalavuuna.model.story.exceptions.ChapterNotFoundException;
import co.com.canalavuuna.model.story.exceptions.SlugInUseException;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Capitulos desde el panel: escribir, publicar (ahora o programado), despublicar, borrar y ordenar. */
public class ManageChaptersUseCase {

    /** Que hacer con la publicacion de un capitulo. */
    public enum PublicationMode { DRAFT, NOW, SCHEDULE }

    private final BookRepository books;
    private final ChapterRepository chapters;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public ManageChaptersUseCase(BookRepository books, ChapterRepository chapters, IdGenerator idGenerator,
                                 Clock clock) {
        this.books = books;
        this.chapters = chapters;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    /** Nuevo capitulo, como borrador, al final del libro. */
    public Chapter create(UUID bookId, ChapterDraft draft) {
        books.findById(bookId).orElseThrow(BookNotFoundException::new);
        requireFreeSlug(bookId, draft.slug(), null);
        int next = chapters.findSummariesByBook(bookId).stream().mapToInt(ChapterSummary::position).max()
                .orElse(-1) + 1;
        return chapters.save(Chapter.create(idGenerator.newId(), bookId, draft, next, clock.instant()));
    }

    /** Libro de un capitulo (para saber a que relato pertenece). */
    public Book bookOf(Chapter chapter) {
        return books.findById(chapter.getBookId()).orElseThrow(BookNotFoundException::new);
    }

    public Chapter get(UUID chapterId) {
        return chapters.findById(chapterId).orElseThrow(ChapterNotFoundException::new);
    }

    public Chapter update(UUID chapterId, int expectedVersion, ChapterDraft draft) {
        Chapter chapter = get(chapterId);
        requireFreeSlug(chapter.getBookId(), draft.slug(), chapterId);
        chapter.edit(draft, expectedVersion, clock.instant());
        return chapters.save(chapter);
    }

    /** {@code at} solo cuenta con {@link PublicationMode#SCHEDULE}. */
    public Chapter changePublication(UUID chapterId, PublicationMode mode, Instant at) {
        Chapter chapter = get(chapterId);
        Instant now = clock.instant();
        switch (mode == null ? PublicationMode.DRAFT : mode) {
            case NOW -> chapter.publishNow(now);
            case SCHEDULE -> chapter.schedule(at, now);
            case DRAFT -> chapter.unpublish(now);
        }
        return chapters.save(chapter);
    }

    public void delete(UUID chapterId) {
        get(chapterId);
        chapters.deleteById(chapterId);
    }

    public List<ChapterSummary> reorder(UUID bookId, List<UUID> orderedIds) {
        books.findById(bookId).orElseThrow(BookNotFoundException::new);
        List<ChapterSummary> ordered = Ordering.apply(chapters.findSummariesByBook(bookId), orderedIds,
                ChapterSummary::id);
        Instant now = clock.instant();
        List<Chapter> moved = new ArrayList<>(ordered.size());
        for (int i = 0; i < ordered.size(); i++) {
            Chapter chapter = get(ordered.get(i).id());
            chapter.moveTo(i, now);
            moved.add(chapter);
        }
        chapters.savePositions(moved);
        return chapters.findSummariesByBook(bookId);
    }

    private void requireFreeSlug(UUID bookId, String slug, UUID exceptId) {
        chapters.findByBookAndSlug(bookId, slug).filter(other -> !other.getId().equals(exceptId)).ifPresent(o -> {
            throw new SlugInUseException();
        });
    }
}

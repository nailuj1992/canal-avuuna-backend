package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookDraft;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.BookOrder;
import co.com.canalavuuna.model.story.exceptions.BookNotEmptyException;
import co.com.canalavuuna.model.story.exceptions.BookNotFoundException;
import co.com.canalavuuna.model.story.exceptions.DuplicateBookKindException;
import co.com.canalavuuna.model.story.exceptions.SlugInUseException;
import co.com.canalavuuna.model.story.exceptions.StoryNotFoundException;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Libros de un relato (panel). Cada relato tiene como mucho un prologo y un epilogo; el prologo se lee siempre
 * primero y el epilogo al final ({@link BookOrder}), asi que el orden manual solo cuenta entre los libros.
 */
public class ManageBooksUseCase {

    private final StoryRepository stories;
    private final BookRepository books;
    private final ChapterRepository chapters;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public ManageBooksUseCase(StoryRepository stories, BookRepository books, ChapterRepository chapters,
                              IdGenerator idGenerator, Clock clock) {
        this.stories = stories;
        this.books = books;
        this.chapters = chapters;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public Book create(UUID storyId, BookDraft draft) {
        stories.findById(storyId).orElseThrow(StoryNotFoundException::new);
        List<Book> existing = books.findByStory(storyId);
        check(existing, draft, null);
        int next = existing.stream().mapToInt(Book::getPosition).max().orElse(-1) + 1;
        return books.save(Book.create(idGenerator.newId(), storyId, draft, next, clock.instant()));
    }

    public Book update(UUID bookId, BookDraft draft) {
        Book book = books.findById(bookId).orElseThrow(BookNotFoundException::new);
        check(books.findByStory(book.getStoryId()), draft, bookId);
        book.update(draft, clock.instant());
        return books.save(book);
    }

    /** Solo libros vacios: borrar capitulos por accidente no tiene vuelta atras. */
    public void delete(UUID bookId) {
        books.findById(bookId).orElseThrow(BookNotFoundException::new);
        if (!chapters.findSummariesByBook(bookId).isEmpty()) {
            throw new BookNotEmptyException();
        }
        books.deleteById(bookId);
    }

    public List<Book> reorder(UUID storyId, List<UUID> orderedIds) {
        stories.findById(storyId).orElseThrow(StoryNotFoundException::new);
        List<Book> ordered = Ordering.apply(books.findByStory(storyId), orderedIds, Book::getId);
        Instant now = clock.instant();
        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).moveTo(i, now);
        }
        books.saveAll(ordered);
        return ordered.stream().sorted(BookOrder.READING).toList();
    }

    private static void check(List<Book> storyBooks, BookDraft draft, UUID exceptId) {
        for (Book other : storyBooks) {
            if (other.getId().equals(exceptId)) {
                continue;
            }
            if (other.getSlug().equals(draft.slug())) {
                throw new SlugInUseException();
            }
            if (draft.kind() != BookKind.BOOK && other.getKind() == draft.kind()) {
                throw new DuplicateBookKindException();
            }
        }
    }
}

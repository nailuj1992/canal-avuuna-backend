package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookOrder;
import co.com.canalavuuna.model.story.BookWithChapters;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterStatus;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.PublishedChapter;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryWithBooks;
import co.com.canalavuuna.model.story.exceptions.ChapterNotFoundException;
import co.com.canalavuuna.model.story.exceptions.StoryNotFoundException;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Lectura publica. Un capitulo es visible cuando su fecha de publicacion ya paso: los programados aparecen solos a su
 * hora, sin tareas en segundo plano. Borradores, programados y relatos o libros sin nada publicado responden 404 o no
 * aparecen, como si no existieran.
 */
public class ReadStoriesUseCase {

    private final StoryRepository stories;
    private final BookRepository books;
    private final ChapterRepository chapters;
    private final Clock clock;

    public ReadStoriesUseCase(StoryRepository stories, BookRepository books, ChapterRepository chapters,
                              Clock clock) {
        this.stories = stories;
        this.books = books;
        this.chapters = chapters;
        this.clock = clock;
    }

    /** Relatos con al menos un capitulo publicado, cada uno con sus libros y capitulos publicados. */
    public List<StoryWithBooks> index() {
        Map<UUID, List<ChapterSummary>> published = publishedByBook();
        Map<UUID, List<Book>> byStory = books.findAll().stream().collect(Collectors.groupingBy(Book::getStoryId));
        return stories.findAllOrdered().stream()
                .map(story -> withPublished(story, byStory.getOrDefault(story.getId(), List.of()), published))
                .filter(s -> !s.books().isEmpty())
                .toList();
    }

    public StoryWithBooks story(String storySlug) {
        Story story = stories.findBySlug(storySlug).orElseThrow(StoryNotFoundException::new);
        StoryWithBooks result = withPublished(story, books.findByStory(story.getId()), publishedByBook());
        if (result.books().isEmpty()) {
            throw new StoryNotFoundException();
        }
        return result;
    }

    public PublishedChapter chapter(String storySlug, String bookSlug, String chapterSlug) {
        Instant now = clock.instant();
        Story story = stories.findBySlug(storySlug).orElseThrow(ChapterNotFoundException::new);
        Book book = books.findByStoryAndSlug(story.getId(), bookSlug).orElseThrow(ChapterNotFoundException::new);
        Chapter chapter = chapters.findByBookAndSlug(book.getId(), chapterSlug)
                .filter(c -> c.statusAt(now) == ChapterStatus.PUBLISHED)
                .orElseThrow(ChapterNotFoundException::new);

        // Secuencia de lectura del relato: prologo, libros, epilogo y, dentro, sus capitulos publicados.
        List<BookWithChapters> storyBooks = withPublished(story, books.findByStory(story.getId()), publishedByBook())
                .books();
        List<PublishedChapter.ChapterLink> sequence = new ArrayList<>();
        List<UUID> ids = new ArrayList<>();
        for (BookWithChapters b : storyBooks) {
            for (ChapterSummary c : b.chapters()) {
                sequence.add(new PublishedChapter.ChapterLink(b.book().getSlug(), b.book().getTitle(), c.slug(),
                        c.title(), b.book().getId(), c.id()));
                ids.add(c.id());
            }
        }
        int at = ids.indexOf(chapter.getId());
        PublishedChapter.ChapterLink previous = at > 0 ? sequence.get(at - 1) : null;
        PublishedChapter.ChapterLink next = at >= 0 && at < sequence.size() - 1 ? sequence.get(at + 1) : null;
        return new PublishedChapter(story, book, chapter, previous, next);
    }

    private Map<UUID, List<ChapterSummary>> publishedByBook() {
        Instant now = clock.instant();
        return chapters.findAllSummaries().stream()
                .filter(c -> c.statusAt(now) == ChapterStatus.PUBLISHED)
                .collect(Collectors.groupingBy(ChapterSummary::bookId));
    }

    private static StoryWithBooks withPublished(Story story, List<Book> storyBooks,
                                                Map<UUID, List<ChapterSummary>> published) {
        return new StoryWithBooks(story, storyBooks.stream()
                .sorted(BookOrder.READING)
                .filter(book -> published.containsKey(book.getId()))
                .map(book -> new BookWithChapters(book, published.get(book.getId())))
                .toList());
    }
}

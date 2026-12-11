package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookOrder;
import co.com.canalavuuna.model.story.BookWithChapters;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.StoryWithBooks;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Todos los relatos con sus libros y capitulos (borradores y programados incluidos), para el panel. */
public class ListStoriesForAdminUseCase {

    private final StoryRepository stories;
    private final BookRepository books;
    private final ChapterRepository chapters;

    public ListStoriesForAdminUseCase(StoryRepository stories, BookRepository books, ChapterRepository chapters) {
        this.stories = stories;
        this.books = books;
        this.chapters = chapters;
    }

    public List<StoryWithBooks> execute() {
        Map<UUID, List<ChapterSummary>> byBook = chapters.findAllSummaries().stream()
                .collect(Collectors.groupingBy(ChapterSummary::bookId));
        Map<UUID, List<Book>> byStory = books.findAll().stream().collect(Collectors.groupingBy(Book::getStoryId));
        return stories.findAllOrdered().stream()
                .map(story -> new StoryWithBooks(story, byStory.getOrDefault(story.getId(), List.of()).stream()
                        .sorted(BookOrder.READING)
                        .map(book -> new BookWithChapters(book, byBook.getOrDefault(book.getId(), List.of())))
                        .toList()))
                .toList();
    }
}

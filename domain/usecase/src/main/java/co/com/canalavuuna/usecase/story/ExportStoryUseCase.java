package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.story.BookOrder;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryExport;
import co.com.canalavuuna.model.story.exceptions.StoryNotFoundException;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.util.UUID;

/** Exportacion de un relato entero (respaldo manual legible): prologo, libros y epilogo con todos sus capitulos. */
public class ExportStoryUseCase {

    private final StoryRepository stories;
    private final BookRepository books;
    private final ChapterRepository chapters;

    public ExportStoryUseCase(StoryRepository stories, BookRepository books, ChapterRepository chapters) {
        this.stories = stories;
        this.books = books;
        this.chapters = chapters;
    }

    public StoryExport execute(UUID storyId) {
        Story story = stories.findById(storyId).orElseThrow(StoryNotFoundException::new);
        return new StoryExport(story, books.findByStory(storyId).stream()
                .sorted(BookOrder.READING)
                .map(book -> new StoryExport.Part(book, chapters.findByBook(book.getId())))
                .toList());
    }
}

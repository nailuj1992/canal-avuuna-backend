package co.com.canalavuuna.model.story;

import java.util.List;

public record StoryWithBooks(Story story, List<BookWithChapters> books) {

    public StoryWithBooks {
        books = List.copyOf(books);
    }
}

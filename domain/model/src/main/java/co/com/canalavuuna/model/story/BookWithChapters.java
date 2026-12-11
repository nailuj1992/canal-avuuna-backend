package co.com.canalavuuna.model.story;

import java.util.List;

public record BookWithChapters(Book book, List<ChapterSummary> chapters) {

    public BookWithChapters {
        chapters = List.copyOf(chapters);
    }
}

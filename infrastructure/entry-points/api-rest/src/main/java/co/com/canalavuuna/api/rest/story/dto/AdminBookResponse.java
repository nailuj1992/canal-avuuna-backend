package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.BookWithChapters;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminBookResponse(UUID id, UUID storyId, BookKind kind, String title, String slug, String description, int position,
                                List<AdminChapterSummaryResponse> chapters) {

    public static AdminBookResponse from(BookWithChapters b, Instant now) {
        return of(b.book(), b.chapters().stream().map(c -> AdminChapterSummaryResponse.from(c, now)).toList());
    }

    public static AdminBookResponse of(Book book, List<AdminChapterSummaryResponse> chapters) {
        return new AdminBookResponse(book.getId(), book.getStoryId(), book.getKind(), book.getTitle(), book.getSlug(),
                book.getDescription(), book.getPosition(), chapters);
    }
}

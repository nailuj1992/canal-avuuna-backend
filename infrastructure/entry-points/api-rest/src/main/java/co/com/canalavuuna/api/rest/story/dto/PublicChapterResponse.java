package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.PublishedChapter;
import com.fasterxml.jackson.annotation.JsonRawValue;

import java.time.Instant;

public record PublicChapterResponse(Story story, Book book, String title, String slug, @JsonRawValue String content,
                                    int wordCount, Instant publishedAt, Instant updatedAt,
                                    PublishedChapter.ChapterLink previous, PublishedChapter.ChapterLink next) {

    public record Story(String title, String slug) {
    }

    public record Book(BookKind kind, String title, String slug) {
    }

    public static PublicChapterResponse from(PublishedChapter p) {
        var c = p.chapter();
        return new PublicChapterResponse(new Story(p.story().getTitle(), p.story().getSlug()),
                new Book(p.book().getKind(), p.book().getTitle(), p.book().getSlug()),
                c.getTitle(), c.getSlug(), c.getContent(), c.getWordCount(), c.getPublishAt(), c.getUpdatedAt(),
                p.previous(), p.next());
    }
}

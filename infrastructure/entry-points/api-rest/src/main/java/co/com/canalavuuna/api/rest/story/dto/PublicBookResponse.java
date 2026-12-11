package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.BookWithChapters;

import java.time.Instant;
import java.util.List;

/** Libro publico con sus capitulos publicados (sin ids ni datos internos). */
public record PublicBookResponse(BookKind kind, String title, String slug, String description,
                                 List<Chapter> chapters) {

    public record Chapter(String title, String slug, int wordCount, Instant publishedAt) {
    }

    public static PublicBookResponse from(BookWithChapters b) {
        return new PublicBookResponse(b.book().getKind(), b.book().getTitle(), b.book().getSlug(),
                b.book().getDescription(),
                b.chapters().stream().map(c -> new Chapter(c.title(), c.slug(), c.wordCount(), c.publishAt()))
                        .toList());
    }
}

package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.adaptation.ContentLocalization;
import co.com.canalavuuna.model.adaptation.LocalizedText;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.BookWithChapters;

import java.time.Instant;
import java.util.List;

/**
 * Libro publico con sus capitulos publicados (sin ids ni datos internos). {@code locale}: idioma en que estan titulo y
 * descripcion (el pedido si estan traducidos; si no, el original español).
 */
public record PublicBookResponse(BookKind kind, String title, String slug, String description, String locale,
                                 List<Chapter> chapters) {

    public record Chapter(String title, String slug, int wordCount, Instant publishedAt, String locale) {
    }

    public static PublicBookResponse from(BookWithChapters b, ContentLocalization localization) {
        LocalizedText text = localization.book(b.book());
        return new PublicBookResponse(b.book().getKind(), text.title(), b.book().getSlug(), text.description(),
                text.locale(), b.chapters().stream().map(c -> {
                    LocalizedText title = localization.chapter(c.id(), c.title());
                    return new Chapter(title.title(), c.slug(), c.wordCount(), c.publishAt(), title.locale());
                }).toList());
    }
}

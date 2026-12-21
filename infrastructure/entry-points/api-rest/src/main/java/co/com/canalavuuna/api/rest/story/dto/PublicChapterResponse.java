package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.PublishedAdaptation;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.PublishedChapter;
import com.fasterxml.jackson.annotation.JsonRawValue;

import java.time.Instant;
import java.util.List;

public record PublicChapterResponse(Story story, Book book, String title, String slug, @JsonRawValue String content,
                                    int wordCount, Instant publishedAt, Instant updatedAt,
                                    PublishedChapter.ChapterLink previous, PublishedChapter.ChapterLink next,
                                    String locale, List<String> availableLocales, Adaptation adaptation) {

    /**
     * Si se lee una adaptacion: de que version del original deriva, si el original cambio despues
     * ({@code outdated}) y cuando se publico. null al leer el original.
     */
    public record Adaptation(String sourceLocale, int sourceVersion, boolean outdated, Instant publishedAt) {
    }

    public record Story(String title, String slug) {
    }

    public record Book(BookKind kind, String title, String slug) {
    }

    /** El original (español). {@code availableLocales}: los idiomas en que se puede leer (original + publicados). */
    public static PublicChapterResponse from(PublishedChapter p, List<String> availableLocales) {
        var c = p.chapter();
        return new PublicChapterResponse(new Story(p.story().getTitle(), p.story().getSlug()),
                new Book(p.book().getKind(), p.book().getTitle(), p.book().getSlug()),
                c.getTitle(), c.getSlug(), c.getContent(), c.getWordCount(), c.getPublishAt(), c.getUpdatedAt(),
                p.previous(), p.next(), AdaptationLocale.SOURCE, availableLocales, null);
    }

    /** Una adaptacion publicada: mismo capitulo y URL, otro texto. Relato, libro y navegacion siguen en español. */
    public static PublicChapterResponse adapted(PublishedChapter p, PublishedAdaptation a, List<String> availableLocales) {
        var c = p.chapter();
        return new PublicChapterResponse(new Story(p.story().getTitle(), p.story().getSlug()),
                new Book(p.book().getKind(), p.book().getTitle(), p.book().getSlug()),
                a.title(), c.getSlug(), a.content(), a.wordCount(), c.getPublishAt(), a.updatedAt(),
                p.previous(), p.next(), a.locale(), availableLocales,
                new Adaptation(AdaptationLocale.SOURCE, a.sourceVersion(), a.outdated(), a.publishedAt()));
    }
}

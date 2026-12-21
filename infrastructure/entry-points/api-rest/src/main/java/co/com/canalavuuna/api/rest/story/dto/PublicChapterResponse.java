package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.ContentLocalization;
import co.com.canalavuuna.model.adaptation.LocalizedText;
import co.com.canalavuuna.model.adaptation.PublishedAdaptation;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.PublishedChapter;
import com.fasterxml.jackson.annotation.JsonRawValue;

import java.time.Instant;
import java.util.List;

/**
 * Capitulo para leer. {@code locale}: idioma del texto que se devuelve (el pedido si hay una adaptacion publicada; si
 * no, el original español). Relato, libro y enlaces anterior/siguiente van traducidos si lo estan, campo a campo.
 */
public record PublicChapterResponse(Story story, Book book, String title, String slug, @JsonRawValue String content,
                                    int wordCount, Instant publishedAt, Instant updatedAt, Link previous, Link next,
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

    /** Otro capitulo (sin ids): lo justo para armar su URL y su titulo. */
    public record Link(String bookSlug, String bookTitle, String slug, String title) {
    }

    /** El original (español). {@code availableLocales}: los idiomas en que se puede leer (original + publicados). */
    public static PublicChapterResponse from(PublishedChapter p, List<String> availableLocales,
                                             ContentLocalization localization) {
        var c = p.chapter();
        return new PublicChapterResponse(story(p, localization), book(p, localization), c.getTitle(), c.getSlug(),
                c.getContent(), c.getWordCount(), c.getPublishAt(), c.getUpdatedAt(),
                link(p.previous(), localization), link(p.next(), localization), AdaptationLocale.SOURCE,
                availableLocales, null);
    }

    /** Una adaptacion publicada: mismo capitulo y URL, otro texto. */
    public static PublicChapterResponse adapted(PublishedChapter p, PublishedAdaptation a,
                                                List<String> availableLocales, ContentLocalization localization) {
        var c = p.chapter();
        return new PublicChapterResponse(story(p, localization), book(p, localization), a.title(), c.getSlug(),
                a.content(), a.wordCount(), c.getPublishAt(), a.updatedAt(), link(p.previous(), localization),
                link(p.next(), localization), a.locale(), availableLocales,
                new Adaptation(AdaptationLocale.SOURCE, a.sourceVersion(), a.outdated(), a.publishedAt()));
    }

    private static Story story(PublishedChapter p, ContentLocalization localization) {
        return new Story(localization.story(p.story()).title(), p.story().getSlug());
    }

    private static Book book(PublishedChapter p, ContentLocalization localization) {
        return new Book(p.book().getKind(), localization.book(p.book()).title(), p.book().getSlug());
    }

    private static Link link(PublishedChapter.ChapterLink link, ContentLocalization localization) {
        if (link == null) {
            return null;
        }
        String bookTitle = localization.books().containsKey(link.bookId())
                ? localization.books().get(link.bookId()).title() : link.bookTitle();
        LocalizedText title = localization.chapter(link.chapterId(), link.title());
        return new Link(link.bookSlug(), bookTitle, link.slug(), title.title());
    }
}

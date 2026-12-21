package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.adaptation.ContentLocalization;
import co.com.canalavuuna.model.adaptation.LocalizedText;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.StoryWithBooks;

import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;

/** Relato en la lista publica: totales de lo publicado y fecha del ultimo capitulo. */
public record PublicStorySummaryResponse(String title, String slug, String description, String locale,
                                         int bookCount, int chapterCount, int wordCount, Instant lastPublishedAt) {

    public static PublicStorySummaryResponse from(StoryWithBooks s, ContentLocalization localization) {
        var chapters = s.books().stream().flatMap(b -> b.chapters().stream()).toList();
        LocalizedText text = localization.story(s.story());
        return new PublicStorySummaryResponse(text.title(), s.story().getSlug(), text.description(), text.locale(),
                s.books().size(), chapters.size(), chapters.stream().mapToInt(ChapterSummary::wordCount).sum(),
                chapters.stream().map(ChapterSummary::publishAt).filter(Objects::nonNull)
                        .max(Comparator.naturalOrder()).orElse(null));
    }
}

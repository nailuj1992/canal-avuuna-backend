package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.StoryWithBooks;

import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;

/** Relato en la lista publica: totales de lo publicado y fecha del ultimo capitulo. */
public record PublicStorySummaryResponse(String title, String slug, String description, int bookCount,
                                         int chapterCount, int wordCount, Instant lastPublishedAt) {

    public static PublicStorySummaryResponse from(StoryWithBooks s) {
        var chapters = s.books().stream().flatMap(b -> b.chapters().stream()).toList();
        return new PublicStorySummaryResponse(s.story().getTitle(), s.story().getSlug(), s.story().getDescription(),
                s.books().size(), chapters.size(), chapters.stream().mapToInt(ChapterSummary::wordCount).sum(),
                chapters.stream().map(ChapterSummary::publishAt).filter(Objects::nonNull)
                        .max(Comparator.naturalOrder()).orElse(null));
    }
}

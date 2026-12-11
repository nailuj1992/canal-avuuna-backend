package co.com.canalavuuna.model.story;

import java.time.Instant;
import java.util.UUID;

/** Capitulo sin su texto: para listas e indices. */
public record ChapterSummary(UUID id, UUID bookId, String title, String slug, int wordCount, int position,
                             Instant publishAt, Instant updatedAt) {

    public ChapterStatus statusAt(Instant now) {
        return ChapterStatus.of(publishAt, now);
    }

    public static ChapterSummary of(Chapter c) {
        return new ChapterSummary(c.getId(), c.getBookId(), c.getTitle(), c.getSlug(), c.getWordCount(),
                c.getPosition(), c.getPublishAt(), c.getUpdatedAt());
    }
}

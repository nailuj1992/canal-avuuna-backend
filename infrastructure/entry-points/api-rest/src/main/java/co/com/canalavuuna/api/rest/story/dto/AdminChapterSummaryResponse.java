package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.story.ChapterStatus;
import co.com.canalavuuna.model.story.ChapterSummary;

import java.time.Instant;
import java.util.UUID;

public record AdminChapterSummaryResponse(UUID id, String title, String slug, int wordCount, int position,
                                          ChapterStatus status, Instant publishAt, Instant updatedAt) {

    public static AdminChapterSummaryResponse from(ChapterSummary c, Instant now) {
        return new AdminChapterSummaryResponse(c.id(), c.title(), c.slug(), c.wordCount(), c.position(),
                c.statusAt(now), c.publishAt(), c.updatedAt());
    }
}

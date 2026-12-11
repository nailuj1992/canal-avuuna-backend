package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterStatus;
import com.fasterxml.jackson.annotation.JsonRawValue;

import java.time.Instant;
import java.util.UUID;

/** {@code content} va como objeto JSON (ya validado al guardar), no como texto. */
public record AdminChapterResponse(UUID id, UUID storyId, UUID bookId, String title, String slug, @JsonRawValue String content,
                                   int wordCount, int position, ChapterStatus status, Instant publishAt, int version,
                                   Instant updatedAt) {

    public static AdminChapterResponse from(Chapter c, UUID storyId, Instant now) {
        return new AdminChapterResponse(c.getId(), storyId, c.getBookId(), c.getTitle(), c.getSlug(), c.getContent(),
                c.getWordCount(), c.getPosition(), c.statusAt(now), c.getPublishAt(), c.getVersion(),
                c.getUpdatedAt());
    }
}

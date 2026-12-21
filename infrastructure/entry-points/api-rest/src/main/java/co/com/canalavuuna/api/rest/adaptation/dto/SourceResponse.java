package co.com.canalavuuna.api.rest.adaptation.dto;

import co.com.canalavuuna.model.story.Chapter;
import com.fasterxml.jackson.annotation.JsonRawValue;

import java.util.UUID;

/** El original actual (español) de una adaptacion, para la vista bilingue. Solo lectura. */
public record SourceResponse(UUID chapterId, UUID bookId, String title, String slug, int version, int wordCount,
                             @JsonRawValue String content) {

    public static SourceResponse from(Chapter c) {
        return new SourceResponse(c.getId(), c.getBookId(), c.getTitle(), c.getSlug(), c.getVersion(),
                c.getWordCount(), c.getContent());
    }
}

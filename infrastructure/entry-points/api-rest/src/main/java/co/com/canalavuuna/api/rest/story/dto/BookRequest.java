package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.story.BookDraft;
import co.com.canalavuuna.model.story.BookKind;
import jakarta.validation.constraints.NotNull;

public record BookRequest(@NotNull BookKind kind, String title, String slug, String description) {

    public BookDraft toDraft() {
        return new BookDraft(kind, title, slug, description);
    }
}

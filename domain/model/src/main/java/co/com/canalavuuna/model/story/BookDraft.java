package co.com.canalavuuna.model.story;

import co.com.canalavuuna.model.story.exceptions.InvalidStoryException;

/** Datos editables de un libro, ya validados. */
public record BookDraft(BookKind kind, String title, String slug, String description) {

    public static final int MAX_DESCRIPTION = 1000;

    public BookDraft {
        if (kind == null) {
            throw new InvalidStoryException("kind is required");
        }
        title = StoryText.title(title);
        slug = StoryText.slug(slug);
        description = description == null || description.isBlank() ? null : description.strip();
        if (description != null && description.length() > MAX_DESCRIPTION) {
            throw new InvalidStoryException("description must have at most " + MAX_DESCRIPTION + " characters");
        }
    }
}

package co.com.canalavuuna.model.story;

import co.com.canalavuuna.model.story.exceptions.InvalidStoryException;

/** Datos editables de un relato (una saga con su prologo, libros y epilogo), ya validados. */
public record StoryDraft(String title, String slug, String description) {

    public static final int MAX_DESCRIPTION = 1000;

    public StoryDraft {
        title = StoryText.title(title);
        slug = StoryText.slug(slug);
        description = description == null || description.isBlank() ? null : description.strip();
        if (description != null && description.length() > MAX_DESCRIPTION) {
            throw new InvalidStoryException("description must have at most " + MAX_DESCRIPTION + " characters");
        }
    }
}

package co.com.canalavuuna.model.story;

import co.com.canalavuuna.model.story.exceptions.InvalidStoryException;

/**
 * Datos editables de un capitulo. {@code content} es el documento del editor (JSON de Tiptap) tal cual; quien lo
 * recibe (api-rest) comprueba que sea un documento y cuenta sus palabras.
 */
public record ChapterDraft(String title, String slug, String content, int wordCount) {

    /** ~1 MB de JSON: un capitulo largo de novela ocupa una fraccion. */
    public static final int MAX_CONTENT = 1_000_000;

    public ChapterDraft {
        title = StoryText.title(title);
        slug = StoryText.slug(slug);
        if (content == null || content.isBlank() || content.length() > MAX_CONTENT) {
            throw new InvalidStoryException("content is required and must be at most " + MAX_CONTENT + " characters");
        }
        if (wordCount < 0) {
            throw new InvalidStoryException("wordCount cannot be negative");
        }
    }
}

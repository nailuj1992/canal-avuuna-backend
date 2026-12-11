package co.com.canalavuuna.model.story;

import co.com.canalavuuna.model.story.exceptions.InvalidStoryException;

import java.util.regex.Pattern;

/** Validaciones comunes de libros y capitulos. */
public final class StoryText {

    public static final int MAX_TITLE = 150;
    public static final int MAX_SLUG = 80;
    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    private StoryText() {
    }

    public static String title(String value) {
        String title = value == null ? "" : value.strip();
        if (title.isEmpty() || title.length() > MAX_TITLE) {
            throw new InvalidStoryException("title must have between 1 and " + MAX_TITLE + " characters");
        }
        return title;
    }

    /** Parte de la URL publica: minusculas, numeros y guiones ("las-cenizas-de-argus"). */
    public static String slug(String value) {
        String slug = value == null ? "" : value.strip();
        if (slug.isEmpty() || slug.length() > MAX_SLUG || !SLUG.matcher(slug).matches()) {
            throw new InvalidStoryException("slug must use lowercase letters, digits and single hyphens (max "
                    + MAX_SLUG + ")");
        }
        return slug;
    }
}

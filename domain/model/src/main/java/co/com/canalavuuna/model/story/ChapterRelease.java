package co.com.canalavuuna.model.story;

import java.time.Instant;
import java.util.UUID;

/** Un capitulo que ya salio al publico, con lo necesario para anunciarlo (titulos y slugs de su ruta publica). */
public record ChapterRelease(UUID chapterId, String storyTitle, String storySlug, String bookTitle, String bookSlug,
                             String chapterTitle, String chapterSlug, Instant publishAt) {
}

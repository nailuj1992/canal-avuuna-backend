package co.com.canalavuuna.model.backup;

import co.com.canalavuuna.model.image.StoryImage;
import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.Story;

import java.time.Instant;
import java.util.List;

/**
 * Todo lo que solo existe en la base de datos: enlaces, relatos, libros, capitulos (con su texto, tambien borradores)
 * y el registro de imagenes. El catalogo de YouTube y los clips de Twitch no entran: se reconstruyen sincronizando.
 * De los clips solo se guardan los ids ocultos en el panel ({@code hiddenClips}), que Twitch no sabe.
 */
public record SiteSnapshot(Instant createdAt, List<SocialLink> links, List<Story> stories, List<Book> books,
                           List<Chapter> chapters, List<StoryImage> images,
                           List<String> hiddenClips) {

    public static final int FORMAT_VERSION = 1;

    public SiteSnapshot {
        links = List.copyOf(links);
        stories = List.copyOf(stories);
        books = List.copyOf(books);
        chapters = List.copyOf(chapters);
        images = List.copyOf(images);
        hiddenClips = List.copyOf(hiddenClips);
    }
}

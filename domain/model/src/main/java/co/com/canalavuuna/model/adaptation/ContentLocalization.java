package co.com.canalavuuna.model.adaptation;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.Story;

import java.util.Map;
import java.util.UUID;

/**
 * Las traducciones publicadas a un idioma de los textos de una pagina publica (relatos, libros y titulos de
 * capitulos). Lo que no esta traducido se muestra en el original español, campo a campo.
 *
 * @param locale        idioma pedido (el original si no se pidio otro o no se admite)
 * @param stories       titulo y descripcion publicados por relato
 * @param books         titulo y descripcion publicados por libro
 * @param chapterTitles titulo de la adaptacion publicada por capitulo
 */
public record ContentLocalization(String locale, Map<UUID, MetadataText> stories, Map<UUID, MetadataText> books,
                                  Map<UUID, String> chapterTitles) {

    public ContentLocalization {
        stories = Map.copyOf(stories);
        books = Map.copyOf(books);
        chapterTitles = Map.copyOf(chapterTitles);
    }

    /** Todo en el original. */
    public static ContentLocalization source() {
        return new ContentLocalization(AdaptationLocale.SOURCE, Map.of(), Map.of(), Map.of());
    }

    public LocalizedText story(Story story) {
        return text(stories.get(story.getId()), story.getTitle(), story.getDescription());
    }

    public LocalizedText book(Book book) {
        return text(books.get(book.getId()), book.getTitle(), book.getDescription());
    }

    public LocalizedText chapter(UUID chapterId, String sourceTitle) {
        String title = chapterId == null ? null : chapterTitles.get(chapterId);
        return title == null ? new LocalizedText(sourceTitle, null, AdaptationLocale.SOURCE)
                : new LocalizedText(title, null, locale);
    }

    private LocalizedText text(MetadataText translated, String title, String description) {
        if (translated == null) {
            return new LocalizedText(title, description, AdaptationLocale.SOURCE);
        }
        // Una descripcion añadida en español despues de traducir se muestra en español hasta que se traduzca.
        String localizedDescription = translated.description() != null ? translated.description() : description;
        return new LocalizedText(translated.title(), localizedDescription, locale);
    }
}

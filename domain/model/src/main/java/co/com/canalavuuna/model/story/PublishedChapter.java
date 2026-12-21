package co.com.canalavuuna.model.story;

/** Capitulo para leer, con el anterior y el siguiente publicados del relato (pueden ser de otro libro, o null). */
public record PublishedChapter(Story story, Book book, Chapter chapter, ChapterLink previous, ChapterLink next) {

    /**
     * Enlace a otro capitulo: lo justo para armar su URL y su titulo. Los ids (internos, no se publican) sirven para
     * buscar sus traducciones.
     */
    public record ChapterLink(String bookSlug, String bookTitle, String slug, String title, java.util.UUID bookId,
                              java.util.UUID chapterId) {
    }
}

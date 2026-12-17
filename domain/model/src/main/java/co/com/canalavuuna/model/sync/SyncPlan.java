package co.com.canalavuuna.model.sync;

import co.com.canalavuuna.model.story.BookKind;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Las operaciones concretas de una sincronizacion, todas en una transaccion. Nunca incluye borrados, cambios de
 * publicacion ni de anuncios, ni movimientos de libros o capitulos existentes.
 *
 * @param expectedRevision revision del relato al analizar: si cambio, no se aplica nada (null con relato nuevo)
 */
public record SyncPlan(UUID storyId, NewStory newStory, Long expectedRevision, List<BookCreation> newBooks,
                       List<BookRename> renamedBooks, List<ChapterCreation> newChapters,
                       List<ChapterUpdate> updatedChapters, Instant now) {

    public SyncPlan {
        newBooks = List.copyOf(newBooks);
        renamedBooks = List.copyOf(renamedBooks);
        newChapters = List.copyOf(newChapters);
        updatedChapters = List.copyOf(updatedChapters);
    }

    public boolean isEmpty() {
        return newStory == null && newBooks.isEmpty() && renamedBooks.isEmpty() && newChapters.isEmpty()
                && updatedChapters.isEmpty();
    }

    public record NewStory(String title, String slug, int position) {
    }

    public record BookCreation(UUID id, BookKind kind, String title, String slug, int position) {
    }

    /** Solo el titulo: slug, tipo, descripcion y posicion no cambian. */
    public record BookRename(UUID bookId, Instant expectedUpdatedAt, String title) {
    }

    /** Siempre como borrador. */
    public record ChapterCreation(UUID id, UUID bookId, String title, String slug, String content, int wordCount,
                                  int position) {
    }

    /** Titulo, slug (el mismo salvo que se pidiera cambiarlo) y texto; nunca publicacion, anuncio ni posicion. */
    public record ChapterUpdate(UUID chapterId, int expectedVersion, String title, String slug, String content,
                                int wordCount) {
    }
}

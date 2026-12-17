package co.com.canalavuuna.model.sync;

import co.com.canalavuuna.model.story.BookKind;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Las operaciones concretas de una sincronizacion, todas en una transaccion. Nunca incluye borrados ni cambios de
 * publicacion o de anuncios. Solo mueve libros o capitulos existentes si el administrador acepto el orden del
 * documento ({@code movedBooks}, {@code movedChapters}).
 *
 * @param expectedRevision revision del relato al analizar: si cambio, no se aplica nada (null con relato nuevo)
 */
public record SyncPlan(UUID storyId, NewStory newStory, Long expectedRevision, List<BookCreation> newBooks,
                       List<BookRename> renamedBooks, List<ChapterCreation> newChapters,
                       List<ChapterUpdate> updatedChapters, Moves moves, Instant now) {

    public SyncPlan {
        newBooks = List.copyOf(newBooks);
        renamedBooks = List.copyOf(renamedBooks);
        newChapters = List.copyOf(newChapters);
        updatedChapters = List.copyOf(updatedChapters);
        moves = moves == null ? Moves.NONE : moves;
    }

    public boolean isEmpty() {
        return newStory == null && newBooks.isEmpty() && renamedBooks.isEmpty() && newChapters.isEmpty()
                && updatedChapters.isEmpty() && moves.isEmpty();
    }

    /** Los libros y capitulos existentes que cambian de posicion (solo con el orden del documento aceptado). */
    public record Moves(List<PositionMove> books, List<PositionMove> chapters) {

        public static final Moves NONE = new Moves(List.of(), List.of());

        public Moves {
            books = List.copyOf(books);
            chapters = List.copyOf(chapters);
        }

        public boolean isEmpty() {
            return books.isEmpty() && chapters.isEmpty();
        }
    }

    /**
     * Un libro (dentro de su relato) o capitulo (dentro de su libro) que pasa de la posicion {@code from} a {@code to}.
     * Nunca cambia de relato ni de libro.
     */
    public record PositionMove(UUID id, UUID parentId, int from, int to) {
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

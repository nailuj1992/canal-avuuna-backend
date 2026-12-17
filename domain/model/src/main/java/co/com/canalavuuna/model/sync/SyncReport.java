package co.com.canalavuuna.model.sync;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Informe final de una sincronizacion aplicada. Se conserva despues de purgar los datos del documento: es el historial.
 *
 * @param booksMoved    libros existentes que cambiaron de posicion (null en informes anteriores a la reorganizacion)
 * @param chaptersMoved capitulos existentes que cambiaron de posicion (idem)
 */
public record SyncReport(UUID storyId, boolean storyCreated, int booksCreated, int booksRenamed,
                         int chaptersCreated, int chaptersUpdated, int unchanged, int excluded, int absent,
                         int imagesUploaded, List<ReportLine> lines, Instant appliedAt, Integer booksMoved,
                         Integer chaptersMoved) {

    public SyncReport {
        lines = lines == null ? List.of() : List.copyOf(lines);
        booksMoved = booksMoved == null ? 0 : booksMoved;
        chaptersMoved = chaptersMoved == null ? 0 : chaptersMoved;
    }

    /** El mismo informe sin el detalle por elemento (para listar el historial). */
    public SyncReport summary() {
        return new SyncReport(storyId, storyCreated, booksCreated, booksRenamed, chaptersCreated, chaptersUpdated,
                unchanged, excluded, absent, imagesUploaded, List.of(), appliedAt, booksMoved, chaptersMoved);
    }
}

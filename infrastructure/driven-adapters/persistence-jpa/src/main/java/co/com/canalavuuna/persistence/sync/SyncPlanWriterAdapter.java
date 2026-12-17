package co.com.canalavuuna.persistence.sync;

import co.com.canalavuuna.model.sync.SyncPlan;
import co.com.canalavuuna.model.sync.exceptions.SyncException;
import co.com.canalavuuna.model.sync.gateways.SyncPlanWriter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

/**
 * Escribe una sincronizacion en una sola transaccion. Bloquea la fila del relato ({@code FOR NO KEY UPDATE}: no choca
 * con las claves foraneas de libros y capitulos, pero si con otra sincronizacion) y comprueba su revision, que sube con
 * cualquier cambio de sus libros y capitulos (triggers de la migracion V12). Cada cambio es ademas condicional (version
 * del capitulo, fecha del libro): si algo no coincide se lanza {@link SyncException} y no queda nada aplicado.
 *
 * <p>Nunca escribe {@code publish_at}, {@code announced_at} ni {@code created_at} de lo que ya existe, y nunca borra.
 * Solo cambia {@code position} si el administrador acepto el orden del documento: en dos fases (primero a posiciones
 * temporales negativas y despues a las finales), para que en ningun momento dos filas compartan posicion aunque se
 * intercambien, y cada movimiento comprueba que la fila sigue en su libro (o relato) y en la posicion que se vio.</p>
 */
@Repository
public class SyncPlanWriterAdapter implements SyncPlanWriter {

    private final JdbcClient jdbc;

    public SyncPlanWriterAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public long currentRevision(UUID storyId) {
        return jdbc.sql("SELECT revision FROM stories.story WHERE id = ?").param(storyId).query(Long.class)
                .optional().orElseThrow(() -> SyncException.stale("the story no longer exists"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void apply(SyncPlan plan) {
        try {
            write(plan);
        } catch (DataIntegrityViolationException e) {
            // Una URL o un prologo creados mientras tanto por otra via: no se aplica nada.
            throw SyncException.stale("the story changed while applying");
        }
    }

    private void write(SyncPlan plan) {
        Timestamp now = Timestamp.from(plan.now());
        UUID storyId = plan.storyId();
        lockStory(plan, now);
        renameBooks(plan, now);
        // Primero se apartan las filas que se mueven, para que lo que se crea no coincida con ellas.
        movePositions(plan.moves(), true);
        for (SyncPlan.BookCreation book : plan.newBooks()) {
            jdbc.sql("INSERT INTO stories.book (id, story_id, kind, title, slug, description, position, created_at, "
                            + "updated_at) VALUES (?, ?, ?, ?, ?, NULL, ?, ?, ?)")
                    .params(book.id(), storyId, book.kind().name(), book.title(), book.slug(), book.position(), now,
                            now)
                    .update();
        }
        for (SyncPlan.ChapterCreation chapter : plan.newChapters()) {
            int inserted = jdbc.sql("INSERT INTO stories.chapter (id, book_id, title, slug, content, word_count, "
                            + "position, publish_at, version, created_at, updated_at, announced_at) "
                            + "SELECT ?, b.id, ?, ?, ?, ?, ?, NULL, 1, ?, ?, NULL FROM stories.book b "
                            + "WHERE b.id = ? AND b.story_id = ?")
                    .params(chapter.id(), chapter.title(), chapter.slug(), chapter.content(), chapter.wordCount(),
                            chapter.position(), now, now, chapter.bookId(), storyId)
                    .update();
            if (inserted != 1) {
                throw SyncException.stale("a book was deleted after the analysis");
            }
        }
        movePositions(plan.moves(), false);
        updateChapters(plan, now);
    }

    private void lockStory(SyncPlan plan, Timestamp now) {
        UUID storyId = plan.storyId();
        if (plan.newStory() != null) {
            jdbc.sql("INSERT INTO stories.story (id, title, slug, description, position, created_at, updated_at) "
                            + "VALUES (?, ?, ?, NULL, ?, ?, ?)")
                    .params(storyId, plan.newStory().title(), plan.newStory().slug(), plan.newStory().position(), now,
                            now)
                    .update();
        } else {
            Long revision = jdbc.sql("SELECT revision FROM stories.story WHERE id = ? FOR NO KEY UPDATE")
                    .param(storyId).query(Long.class).optional()
                    .orElseThrow(() -> SyncException.stale("the story no longer exists"));
            if (!revision.equals(plan.expectedRevision())) {
                throw SyncException.stale("the story changed after the analysis");
            }
        }
    }

    private void renameBooks(SyncPlan plan, Timestamp now) {
        UUID storyId = plan.storyId();
        for (SyncPlan.BookRename rename : plan.renamedBooks()) {
            int updated = jdbc.sql("UPDATE stories.book SET title = ?, updated_at = ? "
                            + "WHERE id = ? AND story_id = ? AND updated_at = ?")
                    .params(rename.title(), now, rename.bookId(), storyId, Timestamp.from(rename.expectedUpdatedAt()))
                    .update();
            if (updated != 1) {
                throw SyncException.stale("a book changed after the analysis");
            }
        }
    }

    /**
     * Fase 1 ({@code toTemporary}): cada fila que se mueve pasa de su posicion a una temporal negativa y unica (ninguna
     * posicion real es negativa). Fase 2: de la temporal a la final. Solo {@code position}: ni la fecha de
     * modificacion, ni la publicacion, ni el anuncio.
     */
    private void movePositions(SyncPlan.Moves moves, boolean toTemporary) {
        List<SyncPlan.PositionMove> books = moves.books();
        for (int i = 0; i < books.size(); i++) {
            SyncPlan.PositionMove move = books.get(i);
            int from = toTemporary ? move.from() : temporary(i);
            int to = toTemporary ? temporary(i) : move.to();
            int updated = jdbc.sql("UPDATE stories.book SET position = ? WHERE id = ? AND story_id = ? "
                            + "AND position = ?")
                    .params(to, move.id(), move.parentId(), from).update();
            requireMoved(updated);
        }
        List<SyncPlan.PositionMove> chapters = moves.chapters();
        for (int i = 0; i < chapters.size(); i++) {
            SyncPlan.PositionMove move = chapters.get(i);
            int from = toTemporary ? move.from() : temporary(i);
            int to = toTemporary ? temporary(i) : move.to();
            int updated = jdbc.sql("UPDATE stories.chapter SET position = ? WHERE id = ? AND book_id = ? "
                            + "AND position = ?")
                    .params(to, move.id(), move.parentId(), from).update();
            requireMoved(updated);
        }
    }

    private static int temporary(int index) {
        return -1 - index;
    }

    private static void requireMoved(int updated) {
        if (updated != 1) {
            throw SyncException.stale("a book or chapter moved after the analysis");
        }
    }

    private void updateChapters(SyncPlan plan, Timestamp now) {
        UUID storyId = plan.storyId();
        for (SyncPlan.ChapterUpdate chapter : plan.updatedChapters()) {
            int updated = jdbc.sql("UPDATE stories.chapter c SET title = ?, slug = ?, content = ?, word_count = ?, "
                            + "version = c.version + 1, updated_at = ? WHERE c.id = ? AND c.version = ? "
                            + "AND c.book_id IN (SELECT b.id FROM stories.book b WHERE b.story_id = ?)")
                    .params(chapter.title(), chapter.slug(), chapter.content(), chapter.wordCount(), now,
                            chapter.chapterId(), chapter.expectedVersion(), storyId)
                    .update();
            if (updated != 1) {
                throw SyncException.stale("a chapter changed after the analysis");
            }
        }
    }
}

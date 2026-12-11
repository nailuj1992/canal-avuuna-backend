package co.com.canalavuuna.model.story.gateways;

import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterSummary;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChapterRepository {

    /** Todos los capitulos sin su texto, por libro y posicion. */
    List<ChapterSummary> findAllSummaries();

    List<ChapterSummary> findSummariesByBook(UUID bookId);

    /** Con texto: solo para respaldos y exportaciones. */
    List<Chapter> findAll();

    /** Con texto, por posicion. */
    List<Chapter> findByBook(UUID bookId);

    Optional<Chapter> findById(UUID id);

    Optional<Chapter> findByBookAndSlug(UUID bookId, String slug);

    Chapter save(Chapter chapter);

    /** Solo cambia posiciones (reordenar): no toca el texto ni la version. */
    void savePositions(List<Chapter> chapters);

    void deleteById(UUID id);
}

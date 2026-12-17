package co.com.canalavuuna.model.story.gateways;

import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterSummary;

import java.time.Instant;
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

    /** Guarda un capitulo nuevo (o completo, desde un respaldo). Para editar uno existente: saveText/savePublication. */
    Chapter save(Chapter chapter);

    /**
     * Solo titulo, URL, texto, palabras, version y fecha de cambio, y solo si la version guardada sigue siendo
     * {@code expectedVersion} (y, si esta publicado o programado, el texto no queda vacio). No toca la publicacion, el
     * anuncio ni la posicion.
     *
     * @return false si no se guardo (alguien lo cambio despues de leerlo, o ya no existe)
     */
    boolean saveText(Chapter chapter, int expectedVersion);

    /**
     * Solo la fecha de publicacion y la de cambio, y solo si la fecha guardada sigue siendo {@code previousPublishAt}
     * (y, para publicar o programar, el capitulo tiene texto). No toca el texto, la version, el anuncio ni la posicion.
     *
     * @return false si no se guardo (cambio mientras tanto, o ya no existe)
     */
    boolean savePublication(Chapter chapter, Instant previousPublishAt);

    /** Solo cambia posiciones (reordenar): no toca el texto ni la version. */
    void savePositions(List<Chapter> chapters);

    void deleteById(UUID id);

    /**
     * Capitulos ya publicados ({@code publishAt <= now}) que aun no se anunciaron, del mas antiguo al mas nuevo, como
     * mucho {@code limit}.
     */
    List<ChapterSummary> findUnannounced(Instant now, int limit);

    /** Solo marca el anuncio: no toca el texto, la version ni la fecha de cambio. */
    void markAnnounced(UUID id, Instant announcedAt);
}

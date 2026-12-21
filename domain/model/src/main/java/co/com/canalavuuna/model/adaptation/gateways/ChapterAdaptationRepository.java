package co.com.canalavuuna.model.adaptation.gateways;

import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChapterAdaptationRepository {

    Optional<ChapterAdaptation> findById(UUID id);

    List<ChapterAdaptation> findByIds(Collection<UUID> ids);

    Optional<ChapterAdaptation> findByChapterAndLocale(UUID chapterId, String targetLocale);

    List<ChapterAdaptation> findByChapter(UUID chapterId);

    /** Las adaptaciones a un idioma de esos capitulos. */
    List<ChapterAdaptation> findByChapters(Collection<UUID> chapterIds, String targetLocale);

    /** Crea la adaptacion; si otra peticion la creo a la vez (mismo capitulo e idioma), devuelve esa. */
    ChapterAdaptation createIfAbsent(ChapterAdaptation adaptation);

    /**
     * En una transaccion: la adaptacion pasa a la version {@code revision} (solo si su {@code lockVersion} sigue siendo
     * {@code expectedLock}), la version queda aprobada (solo si seguia propuesta con {@code expectedEditVersion}) y las
     * demas propuestas basadas en un original igual o anterior quedan reemplazadas.
     *
     * @return false si algo cambio mientras tanto (no se guarda nada)
     */
    boolean approve(ChapterAdaptation adaptation, int expectedLock, AdaptationRevision revision,
                    int expectedEditVersion);

    /** Publicacion (version publicada y fecha), solo si {@code lockVersion} sigue siendo {@code expectedLock}. */
    boolean savePublication(ChapterAdaptation adaptation, int expectedLock);
}

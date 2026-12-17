package co.com.canalavuuna.model.sync.gateways;

import co.com.canalavuuna.model.sync.ChapterDraftContent;
import co.com.canalavuuna.model.sync.ManuscriptBlock;
import co.com.canalavuuna.model.sync.StagedImage;
import co.com.canalavuuna.model.sync.StructureOverride;
import co.com.canalavuuna.model.sync.SyncAnalysis;
import co.com.canalavuuna.model.sync.SyncDecision;
import co.com.canalavuuna.model.sync.SyncReport;
import co.com.canalavuuna.model.sync.SyncSession;
import co.com.canalavuuna.model.sync.SyncView;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/** Sesiones de sincronizacion y sus datos temporales (bloques, imagenes, textos convertidos). */
public interface SyncSessionRepository {

    void save(SyncSession session);

    Optional<SyncSession> findById(UUID id);

    /** Sesiones abiertas (recibiendo o analizadas) que aun no caducaron. */
    int countOpen(Instant now);

    /** Las ultimas sesiones (para recuperar una despues de recargar la pagina). */
    List<SyncSession> findRecent(int limit);

    void saveChunk(UUID sessionId, int chunk, List<ManuscriptBlock> blocks);

    /** Recorre los bloques en orden, una parte cada vez (nunca carga el documento entero). */
    void forEachBlock(UUID sessionId, Consumer<ManuscriptBlock> consumer);

    /** false si ya estaba (misma huella): no se guarda dos veces. */
    boolean saveImage(UUID sessionId, StagedImage image);

    /** Tipo de cada imagen recibida, por huella. */
    Map<String, String> imageTypes(UUID sessionId);

    Optional<StagedImage> findImage(UUID sessionId, String sha256);

    /** Borra los textos convertidos de la sesion (antes de volver a analizar). */
    void deleteDrafts(UUID sessionId);

    void saveDrafts(UUID sessionId, Collection<ChapterDraftContent> drafts);

    Optional<ChapterDraftContent> findDraft(UUID sessionId, String key);

    List<ChapterDraftContent> findDrafts(UUID sessionId, Collection<String> keys);

    /** Los datos de cada capitulo detectado sin su documento ({@code content} null), para comparar. */
    List<ChapterDraftContent> findDraftFacts(UUID sessionId);

    void saveAnalysis(UUID sessionId, SyncAnalysis analysis);

    Optional<SyncAnalysis> findAnalysis(UUID sessionId);

    void saveOverrides(UUID sessionId, List<StructureOverride> overrides);

    List<StructureOverride> findOverrides(UUID sessionId);

    void saveDecisions(UUID sessionId, List<SyncDecision> decisions);

    List<SyncDecision> findDecisions(UUID sessionId);

    /**
     * Guarda el informe. Si la sincronizacion creo el relato, la sesion queda asociada a el (para su historial).
     */
    void saveReport(UUID sessionId, SyncReport report);

    /**
     * Historial: las sincronizaciones aplicadas, de la mas reciente a la mas antigua, con su informe sin el detalle por
     * elemento (sin analisis). Con {@code storyId} null, las de cualquier relato.
     */
    List<SyncView> findHistory(UUID storyId, int limit);

    Optional<SyncReport> findReport(UUID sessionId);

    /** Borra bloques, imagenes y textos convertidos (al aplicar, cancelar o caducar); el informe se conserva. */
    void purgeData(UUID sessionId);

    /** Sesiones abiertas caducadas o terminadas cuyos datos temporales siguen guardados. */
    List<UUID> findPurgeable(Instant now);
}

package co.com.canalavuuna.model.adaptation.gateways;

import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.GenerationStatus;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdaptationGenerationRepository {

    /**
     * Pone en cola la generacion, salvo que la adaptacion ya tenga una activa (en cola o en curso): entonces devuelve
     * esa y no guarda nada (dos peticiones a la vez no generan ni cobran dos veces).
     */
    AdaptationGeneration enqueue(AdaptationGeneration generation);

    Optional<AdaptationGeneration> findById(UUID id);

    Optional<AdaptationGeneration> findLatest(UUID adaptationId);

    /** Historial de intentos, del mas nuevo al mas antiguo. */
    List<AdaptationGeneration> findByAdaptation(UUID adaptationId);

    /** Generaciones creadas en [from, to), de la mas nueva a la mas antigua (historial de IA). */
    List<AdaptationGeneration> findCreatedBetween(Instant from, Instant to);

    /** Todas las generaciones de esas adaptaciones (informe de costes). */
    List<AdaptationGeneration> findByAdaptations(Collection<UUID> adaptationIds);

    List<AdaptationGeneration> findByStatus(GenerationStatus status);

    /** Pasa de QUEUED a RUNNING (con los datos de inicio) solo si seguia en cola: un solo trabajador la ejecuta. */
    boolean claim(AdaptationGeneration generation);

    /** Guarda progreso, consumo y resultado. */
    void save(AdaptationGeneration generation);

    /**
     * Generaciones con IA creadas desde {@code since} (limite diario): las de capitulos y las de titulos de relatos y
     * libros (adaptation.metadata_generation), que comparten el mismo tope de gasto.
     */
    long countCreatedSince(Instant since);
}

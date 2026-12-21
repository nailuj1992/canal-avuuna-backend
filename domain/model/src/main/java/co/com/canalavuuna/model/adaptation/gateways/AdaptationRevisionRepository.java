package co.com.canalavuuna.model.adaptation.gateways;

import co.com.canalavuuna.model.adaptation.AdaptationRevision;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface AdaptationRevisionRepository {

    /** Guarda una version nueva con el siguiente numero de su adaptacion (lo devuelve con el numero asignado). */
    AdaptationRevision insert(AdaptationRevision revision);

    Optional<AdaptationRevision> findById(UUID id);

    /** Solo los titulos de esas versiones, por id (indices publicos: sin cargar los textos). */
    Map<UUID, String> findTitles(Collection<UUID> ids);

    /** Todas las versiones de una adaptacion, de la mas nueva a la mas antigua (historial). */
    List<AdaptationRevision> findByAdaptation(UUID adaptationId);

    /** Propuestas sin revisar, de la mas nueva a la mas antigua. */
    List<AdaptationRevision> findPending(UUID adaptationId);

    /** Solo titulo, texto, palabras y edicion, si sigue propuesta con {@code expectedEditVersion}. */
    boolean saveEdit(AdaptationRevision revision, int expectedEditVersion);

    /** Solo el descarte, si seguia propuesta con {@code expectedEditVersion}. */
    boolean saveDiscard(AdaptationRevision revision, int expectedEditVersion);
}

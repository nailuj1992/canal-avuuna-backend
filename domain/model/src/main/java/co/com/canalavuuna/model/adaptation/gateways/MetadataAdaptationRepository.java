package co.com.canalavuuna.model.adaptation.gateways;

import co.com.canalavuuna.model.adaptation.MetadataAdaptation;
import co.com.canalavuuna.model.adaptation.MetadataKind;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MetadataAdaptationRepository {

    List<MetadataAdaptation> findByIds(Collection<UUID> ids);

    Optional<MetadataAdaptation> find(MetadataKind kind, UUID entityId, String targetLocale);

    /** Las traducciones a un idioma de esos relatos o libros. */
    List<MetadataAdaptation> findByEntities(MetadataKind kind, Collection<UUID> entityIds, String targetLocale);

    /** Crea la fila; si otra peticion la creo a la vez (misma entidad e idioma), devuelve esa. */
    MetadataAdaptation createIfAbsent(MetadataAdaptation adaptation);

    /**
     * Guarda propuesta y publicacion (con {@code lockVersion} ya incrementada) solo si la guardada sigue en
     * {@code expectedLock}.
     *
     * @return false si alguien la cambio mientras tanto (no se guarda nada)
     */
    boolean save(MetadataAdaptation adaptation, int expectedLock);
}

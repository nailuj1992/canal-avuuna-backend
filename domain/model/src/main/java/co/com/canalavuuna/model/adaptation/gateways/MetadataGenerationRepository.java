package co.com.canalavuuna.model.adaptation.gateways;

import co.com.canalavuuna.model.adaptation.MetadataGeneration;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MetadataGenerationRepository {

    void insert(MetadataGeneration generation);

    /** Generaciones creadas en [from, to), de la mas nueva a la mas antigua (historial de IA). */
    List<MetadataGeneration> findCreatedBetween(Instant from, Instant to);

    /** Generaciones de esas traducciones, de la mas nueva a la mas antigua. */
    List<MetadataGeneration> findByAdaptations(Collection<UUID> metadataAdaptationIds);
}

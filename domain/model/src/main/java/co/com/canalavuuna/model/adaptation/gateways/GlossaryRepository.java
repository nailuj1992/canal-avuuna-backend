package co.com.canalavuuna.model.adaptation.gateways;

import co.com.canalavuuna.model.adaptation.GlossaryTerm;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GlossaryRepository {

    /** Todos los terminos de un idioma de destino, por termino de origen. */
    List<GlossaryTerm> findByTargetLocale(String targetLocale);

    Optional<GlossaryTerm> findById(UUID id);

    /** Crea o actualiza. Lanza {@code AdaptationException.duplicateTerm()} si el termino ya existe (otro id). */
    GlossaryTerm save(GlossaryTerm term);

    void deleteById(UUID id);
}

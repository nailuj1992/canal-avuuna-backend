package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.GlossaryTerm;
import co.com.canalavuuna.model.adaptation.GlossaryTreatment;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.gateways.GlossaryRepository;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Glosario de las adaptaciones: se amplia desde el panel, sin tocar el codigo. */
public class ManageGlossaryUseCase {

    private final GlossaryRepository glossary;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public ManageGlossaryUseCase(GlossaryRepository glossary, IdGenerator idGenerator, Clock clock) {
        this.glossary = glossary;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public List<GlossaryTerm> list(String targetLocale) {
        return glossary.findByTargetLocale(AdaptationLocale.target(targetLocale));
    }

    public GlossaryTerm create(String targetLocale, String sourceTerm, String targetTerm, GlossaryTreatment treatment,
                               String notes, Boolean active) {
        Instant now = clock.instant();
        return glossary.save(new GlossaryTerm(idGenerator.newId(), AdaptationLocale.SOURCE, targetLocale, sourceTerm,
                targetTerm, treatment, notes, active == null || active, now, now));
    }

    public GlossaryTerm update(UUID id, String sourceTerm, String targetTerm, GlossaryTreatment treatment, String notes,
                               Boolean active) {
        GlossaryTerm current = glossary.findById(id).orElseThrow(AdaptationException::termNotFound);
        return glossary.save(new GlossaryTerm(id, current.sourceLocale(), current.targetLocale(), sourceTerm,
                targetTerm, treatment, notes, active == null ? current.active() : active, current.createdAt(),
                clock.instant()));
    }

    public void delete(UUID id) {
        glossary.findById(id).orElseThrow(AdaptationException::termNotFound);
        glossary.deleteById(id);
    }
}

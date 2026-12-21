package co.com.canalavuuna.persistence.adaptation;

import co.com.canalavuuna.model.adaptation.GlossaryTerm;
import co.com.canalavuuna.model.adaptation.GlossaryTreatment;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.gateways.GlossaryRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class GlossaryRepositoryAdapter implements GlossaryRepository {

    private final GlossaryTermJpaRepository jpa;

    public GlossaryRepositoryAdapter(GlossaryTermJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<GlossaryTerm> findByTargetLocale(String targetLocale) {
        return jpa.findByTargetLocaleOrderBySourceTerm(targetLocale).stream()
                .map(GlossaryRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GlossaryTerm> findById(UUID id) {
        return jpa.findById(id).map(GlossaryRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public GlossaryTerm save(GlossaryTerm t) {
        if (jpa.existsOther(t.sourceLocale(), t.targetLocale(), t.sourceTerm(), t.id())) {
            throw AdaptationException.duplicateTerm();
        }
        GlossaryTermEntity e = jpa.findById(t.id()).orElseGet(GlossaryTermEntity::new);
        e.setId(t.id());
        e.setSourceLocale(t.sourceLocale());
        e.setTargetLocale(t.targetLocale());
        e.setSourceTerm(t.sourceTerm());
        e.setTargetTerm(t.targetTerm());
        e.setTreatment(t.treatment().name());
        e.setNotes(t.notes());
        e.setActive(t.active());
        e.setCreatedAt(t.createdAt());
        e.setUpdatedAt(t.updatedAt());
        return toDomain(jpa.save(e));
    }

    @Override
    @Transactional
    public void deleteById(UUID id) {
        jpa.deleteById(id);
    }

    static GlossaryTerm toDomain(GlossaryTermEntity e) {
        return new GlossaryTerm(e.getId(), e.getSourceLocale(), e.getTargetLocale(), e.getSourceTerm(),
                e.getTargetTerm(), GlossaryTreatment.valueOf(e.getTreatment()), e.getNotes(), e.isActive(),
                e.getCreatedAt(), e.getUpdatedAt());
    }
}

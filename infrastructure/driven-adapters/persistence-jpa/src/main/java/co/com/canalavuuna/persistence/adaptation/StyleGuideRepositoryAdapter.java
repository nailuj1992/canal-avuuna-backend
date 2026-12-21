package co.com.canalavuuna.persistence.adaptation;

import co.com.canalavuuna.model.adaptation.StyleGuide;
import co.com.canalavuuna.model.adaptation.gateways.StyleGuideRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class StyleGuideRepositoryAdapter implements StyleGuideRepository {

    private final StyleGuideJpaRepository jpa;

    public StyleGuideRepositoryAdapter(StyleGuideJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StyleGuide> find(String targetLocale) {
        return jpa.findById(targetLocale).filter(e -> e.getVersion() > 0).map(StyleGuideRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public boolean save(StyleGuide g, int expectedVersion) {
        if (expectedVersion == 0) {
            jpa.insertEmpty(g.targetLocale(), g.updatedAt());
        }
        StyleGuideEntity e = new StyleGuideEntity();
        e.setTargetLocale(g.targetLocale());
        e.setNarrativeVoice(g.narrativeVoice());
        e.setTone(g.tone());
        e.setFormality(g.formality());
        e.setDialogueStyle(g.dialogueStyle());
        e.setProperNouns(g.properNouns());
        e.setTerminology(g.terminology());
        e.setCulturalAdaptation(g.culturalAdaptation());
        e.setEmotionalIntent(g.emotionalIntent());
        e.setAdditionalRules(g.additionalRules());
        e.setVersion(g.version());
        e.setUpdatedAt(g.updatedAt());
        return jpa.updateIfVersion(e, expectedVersion) == 1;
    }

    static StyleGuide toDomain(StyleGuideEntity e) {
        return new StyleGuide(e.getTargetLocale(), e.getNarrativeVoice(), e.getTone(), e.getFormality(),
                e.getDialogueStyle(), e.getProperNouns(), e.getTerminology(), e.getCulturalAdaptation(),
                e.getEmotionalIntent(), e.getAdditionalRules(), e.getVersion(), e.getUpdatedAt());
    }
}

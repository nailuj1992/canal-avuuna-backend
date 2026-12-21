package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.StyleGuide;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.gateways.StyleGuideRepository;

import java.time.Clock;

/** Guia de estilo de las adaptaciones a cada idioma (en la base de datos, editable desde el panel). */
public class ManageStyleGuideUseCase {

    private final StyleGuideRepository guides;
    private final Clock clock;

    public ManageStyleGuideUseCase(StyleGuideRepository guides, Clock clock) {
        this.guides = guides;
        this.clock = clock;
    }

    public StyleGuide get(String targetLocale) {
        String locale = AdaptationLocale.target(targetLocale);
        return guides.find(locale).orElseGet(() -> StyleGuide.empty(locale, clock.instant()));
    }

    /** Guarda si nadie la cambio desde que se abrio ({@code guide.version()} = la version leida). */
    public StyleGuide save(StyleGuide guide) {
        StyleGuide toSave = new StyleGuide(guide.targetLocale(), guide.narrativeVoice(), guide.tone(),
                guide.formality(), guide.dialogueStyle(), guide.properNouns(), guide.terminology(),
                guide.culturalAdaptation(), guide.emotionalIntent(), guide.additionalRules(), guide.version() + 1,
                clock.instant());
        if (!guides.save(toSave, guide.version())) {
            throw AdaptationException.conflict();
        }
        return get(guide.targetLocale());
    }
}

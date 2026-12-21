package co.com.canalavuuna.api.rest.adaptation.dto;

import co.com.canalavuuna.model.adaptation.StyleGuide;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Guia de estilo. {@code version}: la que se leyo (0 si no existia). */
public record StyleGuideRequest(@Size(max = 2000) String narrativeVoice, @Size(max = 2000) String tone,
                                @Size(max = 2000) String formality, @Size(max = 2000) String dialogueStyle,
                                @Size(max = 2000) String properNouns, @Size(max = 2000) String terminology,
                                @Size(max = 2000) String culturalAdaptation, @Size(max = 2000) String emotionalIntent,
                                @Size(max = 4000) String additionalRules, @NotNull Integer version) {

    public StyleGuide toGuide(String locale) {
        return new StyleGuide(locale, narrativeVoice, tone, formality, dialogueStyle, properNouns, terminology,
                culturalAdaptation, emotionalIntent, additionalRules, version, Instant.EPOCH);
    }
}

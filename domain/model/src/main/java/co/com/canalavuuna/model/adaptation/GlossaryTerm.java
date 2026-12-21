package co.com.canalavuuna.model.adaptation;

import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;

import java.time.Instant;
import java.util.UUID;

/** Decision terminologica del proyecto (p. ej. "Legión Ardiente" -> "Burning Legion", terminologia oficial). */
public record GlossaryTerm(UUID id, String sourceLocale, String targetLocale, String sourceTerm, String targetTerm,
                           GlossaryTreatment treatment, String notes, boolean active, Instant createdAt,
                           Instant updatedAt) {

    public static final int MAX_TERM = 120;
    public static final int MAX_NOTES = 500;

    public GlossaryTerm {
        sourceLocale = AdaptationLocale.SOURCE;
        targetLocale = AdaptationLocale.target(targetLocale);
        sourceTerm = term(sourceTerm, "sourceTerm");
        targetTerm = term(targetTerm, "targetTerm");
        if (treatment == null) {
            throw AdaptationException.invalidTerm("treatment is required");
        }
        notes = notes == null || notes.isBlank() ? null : notes.strip();
        if (notes != null && notes.length() > MAX_NOTES) {
            throw AdaptationException.invalidTerm("notes must be at most " + MAX_NOTES + " characters");
        }
    }

    private static String term(String value, String field) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty() || text.length() > MAX_TERM || text.chars().anyMatch(Character::isISOControl)) {
            throw AdaptationException.invalidTerm(field + " is required and must be at most " + MAX_TERM
                    + " characters");
        }
        return text;
    }
}

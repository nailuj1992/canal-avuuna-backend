package co.com.canalavuuna.model.adaptation;

import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Guia editorial de las adaptaciones a un idioma. Vive en la base de datos (se edita desde el panel), no en el codigo.
 * Cada campo es texto libre; los vacios no se envian al proveedor de IA. {@code version} evita pisar cambios.
 */
public record StyleGuide(String targetLocale, String narrativeVoice, String tone, String formality,
                         String dialogueStyle, String properNouns, String terminology, String culturalAdaptation,
                         String emotionalIntent, String additionalRules, int version, Instant updatedAt) {

    public static final int MAX_FIELD = 2000;
    public static final int MAX_RULES = 4000;

    public StyleGuide {
        targetLocale = AdaptationLocale.target(targetLocale);
        narrativeVoice = field(narrativeVoice, MAX_FIELD);
        tone = field(tone, MAX_FIELD);
        formality = field(formality, MAX_FIELD);
        dialogueStyle = field(dialogueStyle, MAX_FIELD);
        properNouns = field(properNouns, MAX_FIELD);
        terminology = field(terminology, MAX_FIELD);
        culturalAdaptation = field(culturalAdaptation, MAX_FIELD);
        emotionalIntent = field(emotionalIntent, MAX_FIELD);
        additionalRules = field(additionalRules, MAX_RULES);
    }

    public static StyleGuide empty(String targetLocale, Instant now) {
        return new StyleGuide(targetLocale, null, null, null, null, null, null, null, null, null, 0, now);
    }

    /** Secciones con texto, en orden, con su titulo en ingles (para las instrucciones). */
    public Map<String, String> sections() {
        Map<String, String> sections = new LinkedHashMap<>();
        put(sections, "Narrative voice and perspective", narrativeVoice);
        put(sections, "Tone", tone);
        put(sections, "Formality", formality);
        put(sections, "Dialogue style", dialogueStyle);
        put(sections, "Proper nouns", properNouns);
        put(sections, "Warcraft terminology", terminology);
        put(sections, "Cultural adaptation", culturalAdaptation);
        put(sections, "Emotional intent", emotionalIntent);
        put(sections, "Additional rules", additionalRules);
        return sections;
    }

    private static void put(Map<String, String> sections, String name, String value) {
        if (value != null) {
            sections.put(name, value);
        }
    }

    private static String field(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        if (text.length() > max) {
            throw AdaptationException.invalid("each style guide field must be at most " + max + " characters");
        }
        return text;
    }
}

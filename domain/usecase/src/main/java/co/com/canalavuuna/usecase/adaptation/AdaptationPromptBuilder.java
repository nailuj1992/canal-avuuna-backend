package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationBatch;
import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.AdaptationUnit;
import co.com.canalavuuna.model.adaptation.AiPrompt;
import co.com.canalavuuna.model.adaptation.GlossaryTerm;
import co.com.canalavuuna.model.adaptation.StyleGuide;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationDocumentCodec;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Instrucciones para la IA: traductora y editora narrativa, nunca coautora. Las reglas fijas (no inventar, no resumir,
 * respetar el glosario y el marcado...) estan aqui; la guia de estilo y el glosario vienen de la base de datos. Solo
 * se envian los terminos del glosario que aparecen en el bloque (menos tokens). Cambiar estas instrucciones de forma
 * que cambie el resultado = subir {@link #PROMPT_VERSION} (queda registrada en cada generacion).
 */
public class AdaptationPromptBuilder {

    public static final String PROMPT_VERSION = "adapt-v1";

    private static final List<String> RULES = List.of(
            "Act as a literary translator and narrative editor, never as a co-author.",
            "Do not invent events, details, characters or dialogue that are not in the original.",
            "Do not change relationships between characters or canonical events.",
            "Do not rename or translate proper names unless the glossary says so.",
            "Do not remove narrative information and do not summarize: every unit must be fully adapted.",
            "Keep dialogues as dialogues: never turn direct speech into indirect narration. Keep their intent.",
            "Avoid stiff literal translation: adapt idioms and expressions so the text reads naturally.",
            "Keep the structure: exactly one output unit per input unit, same ids, same order.",
            "Keep the inline markup tags <b>, <i>, <u>, <s> and <br/> around the equivalent words; use no other tags.",
            "Keep the characters &amp; &lt; &gt; escaped exactly as in the input.",
            "Follow the glossary strictly.");

    private final AdaptationDocumentCodec codec;

    public AdaptationPromptBuilder(AdaptationDocumentCodec codec) {
        this.codec = codec;
    }

    public AiPrompt build(String targetLocale, AdaptationBatch batch, StyleGuide guide, List<GlossaryTerm> glossary,
                          int maxOutputTokens) {
        String language = AdaptationLocale.englishName(targetLocale);
        String source = AdaptationLocale.englishName(AdaptationLocale.SOURCE);
        StringBuilder system = new StringBuilder()
                .append("You adapt chapters of a fantasy saga set in the World of Warcraft universe from ")
                .append(source).append(" (the original, always authoritative) into ").append(language)
                .append(". The goal is a natural ").append(language)
                .append(" version that keeps the meaning, narrative intent, the characters' personalities, the ")
                .append("historical context, plot continuity, emotional tone and literary style.\n\nRules:\n");
        RULES.forEach(rule -> system.append("- ").append(rule).append('\n'));

        Map<String, String> sections = guide == null ? Map.of() : guide.sections();
        if (!sections.isEmpty()) {
            system.append("\nEditorial style guide:\n");
            sections.forEach((name, text) -> system.append("- ").append(name).append(": ").append(text).append('\n'));
        }
        List<GlossaryTerm> terms = relevantTerms(batch, glossary);
        if (!terms.isEmpty()) {
            system.append("\nGlossary (source term => required ").append(language).append(" term):\n");
            for (GlossaryTerm term : terms) {
                system.append("- ").append(term.sourceTerm()).append(" => ").append(term.targetTerm()).append(" (")
                        .append(treatment(term)).append(')');
                if (term.notes() != null) {
                    system.append(". Note: ").append(term.notes());
                }
                system.append('\n');
            }
        }
        system.append("""

                Input: a JSON object with the story, book, optional "chapterTitle", the context ("precedingOriginal", \
                "precedingAdapted", "previousChapterEnding": for continuity only, do not translate them) and "units" \
                ([{"id", "kind", "text"}]).
                Output: only a JSON object {"title": string or null, "units": [{"id": string, "text": string}]} with \
                the adapted chapter title (null if no chapterTitle was given) and every unit adapted.""");
        if (!batch.units().isEmpty()) {
            system.append("\nThis input has ").append(batch.units().size()).append(" units (")
                    .append(batch.units().getFirst().id()).append(" to ").append(batch.units().getLast().id())
                    .append("): return all ").append(batch.units().size())
                    .append(", even very short lines, never merging or skipping any.");
        }
        return new AiPrompt(system.toString(), codec.encodeBatch(batch), maxOutputTokens);
    }

    private static String treatment(GlossaryTerm term) {
        return switch (term.treatment()) {
            case KEEP -> "keep untranslated";
            case OFFICIAL -> "official Warcraft terminology";
            case PROPER_NOUN -> "proper noun, do not translate";
            case TRANSLATE -> "preferred translation";
        };
    }

    /** Terminos activos que aparecen en el bloque o en el titulo (sin distinguir mayusculas ni tildes). */
    static List<GlossaryTerm> relevantTerms(AdaptationBatch batch, List<GlossaryTerm> glossary) {
        StringBuilder text = new StringBuilder(batch.chapterTitle() == null ? "" : batch.chapterTitle());
        for (AdaptationUnit unit : batch.units()) {
            text.append('\n').append(unit.markup());
        }
        String haystack = fold(text.toString());
        return glossary.stream().filter(GlossaryTerm::active)
                .filter(term -> haystack.contains(fold(term.sourceTerm())))
                .toList();
    }

    static String fold(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}

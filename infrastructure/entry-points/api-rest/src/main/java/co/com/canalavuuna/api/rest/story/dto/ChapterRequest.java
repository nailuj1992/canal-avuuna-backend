package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.api.rest.story.TiptapDocument;
import co.com.canalavuuna.model.story.ChapterDraft;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

/** {@code version}: la que tenia el capitulo al abrirlo (solo al editar; al crear se ignora). */
public record ChapterRequest(String title, String slug, @NotNull JsonNode content, Integer version) {

    /** {@code imageUrlPrefix}: de donde pueden venir las imagenes (null = no se admiten). */
    public ChapterDraft toDraft(String imageUrlPrefix) {
        int words = TiptapDocument.validateAndCountWords(content, imageUrlPrefix);
        return new ChapterDraft(title, slug, content.toString(), words);
    }
}

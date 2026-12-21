package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.adaptation.ContentLocalization;
import co.com.canalavuuna.model.adaptation.LocalizedText;
import co.com.canalavuuna.model.story.StoryWithBooks;

import java.util.List;

/** Un relato con sus libros publicados en orden de lectura (prologo, libros, epilogo). */
public record PublicStoryResponse(String title, String slug, String description, String locale,
                                  List<PublicBookResponse> books) {

    public static PublicStoryResponse from(StoryWithBooks s, ContentLocalization localization) {
        LocalizedText text = localization.story(s.story());
        return new PublicStoryResponse(text.title(), s.story().getSlug(), text.description(), text.locale(),
                s.books().stream().map(b -> PublicBookResponse.from(b, localization)).toList());
    }
}

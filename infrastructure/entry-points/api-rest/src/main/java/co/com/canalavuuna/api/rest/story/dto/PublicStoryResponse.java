package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.story.StoryWithBooks;

import java.util.List;

/** Un relato con sus libros publicados en orden de lectura (prologo, libros, epilogo). */
public record PublicStoryResponse(String title, String slug, String description, List<PublicBookResponse> books) {

    public static PublicStoryResponse from(StoryWithBooks s) {
        return new PublicStoryResponse(s.story().getTitle(), s.story().getSlug(), s.story().getDescription(),
                s.books().stream().map(PublicBookResponse::from).toList());
    }
}

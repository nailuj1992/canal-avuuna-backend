package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryWithBooks;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminStoryResponse(UUID id, String title, String slug, String description, int position,
                                 List<AdminBookResponse> books) {

    public static AdminStoryResponse from(StoryWithBooks s, Instant now) {
        return of(s.story(), s.books().stream().map(b -> AdminBookResponse.from(b, now)).toList());
    }

    public static AdminStoryResponse of(Story story, List<AdminBookResponse> books) {
        return new AdminStoryResponse(story.getId(), story.getTitle(), story.getSlug(), story.getDescription(),
                story.getPosition(), books);
    }
}

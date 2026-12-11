package co.com.canalavuuna.api.rest.story.dto;

import co.com.canalavuuna.model.story.StoryDraft;

public record StoryRequest(String title, String slug, String description) {

    public StoryDraft toDraft() {
        return new StoryDraft(title, slug, description);
    }
}

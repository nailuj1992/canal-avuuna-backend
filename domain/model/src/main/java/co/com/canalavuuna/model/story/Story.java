package co.com.canalavuuna.model.story;

import co.com.canalavuuna.model.AggregateRoot;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/** Un relato: una saga con su prologo, sus libros y su epilogo. Se muestra si tiene capitulos publicados. */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Story extends AggregateRoot {

    private final UUID id;
    private String title;
    private String slug;
    private String description;
    private int position;
    private final Instant createdAt;
    private Instant updatedAt;

    public static Story create(UUID id, StoryDraft draft, int position, Instant now) {
        return Story.builder().id(id).title(draft.title()).slug(draft.slug()).description(draft.description())
                .position(position).createdAt(now).updatedAt(now).build();
    }

    public void update(StoryDraft draft, Instant now) {
        this.title = draft.title();
        this.slug = draft.slug();
        this.description = draft.description();
        this.updatedAt = now;
    }

    public void moveTo(int newPosition, Instant now) {
        if (newPosition != position) {
            this.position = newPosition;
            this.updatedAt = now;
        }
    }
}

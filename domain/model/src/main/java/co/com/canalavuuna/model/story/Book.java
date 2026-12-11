package co.com.canalavuuna.model.story;

import co.com.canalavuuna.model.AggregateRoot;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/** Un libro de un relato (prologo, libro o epilogo). Se muestra en el sitio solo si tiene capitulos publicados. */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Book extends AggregateRoot {

    private final UUID id;
    private final UUID storyId;
    private BookKind kind;
    private String title;
    private String slug;
    private String description;
    private int position;
    private final Instant createdAt;
    private Instant updatedAt;

    public static Book create(UUID id, UUID storyId, BookDraft draft, int position, Instant now) {
        return Book.builder().id(id).storyId(storyId).kind(draft.kind()).title(draft.title()).slug(draft.slug())
                .description(draft.description()).position(position).createdAt(now).updatedAt(now).build();
    }

    public void update(BookDraft draft, Instant now) {
        this.kind = draft.kind();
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

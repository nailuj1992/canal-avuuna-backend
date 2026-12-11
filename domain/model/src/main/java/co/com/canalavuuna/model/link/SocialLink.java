package co.com.canalavuuna.model.link;

import co.com.canalavuuna.model.AggregateRoot;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * Un enlace de la lista oficial (red social, canal, comunidad). {@code position} ordena la lista (menor primero);
 * {@code visible = false} lo oculta de la pagina publica sin borrarlo (p. ej. Kick, mientras no se use).
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SocialLink extends AggregateRoot {

    private final UUID id;
    private Platform platform;
    private String label;
    private String url;
    private String description;
    private boolean visible;
    private int position;
    private final Instant createdAt;
    private Instant updatedAt;

    public static SocialLink create(UUID id, LinkDraft draft, int position, Instant now) {
        return SocialLink.builder()
                .id(id)
                .platform(draft.platform())
                .label(draft.label())
                .url(draft.url())
                .description(draft.description())
                .visible(draft.visible())
                .position(position)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    public void update(LinkDraft draft, Instant now) {
        this.platform = draft.platform();
        this.label = draft.label();
        this.url = draft.url();
        this.description = draft.description();
        this.visible = draft.visible();
        this.updatedAt = now;
    }

    public void moveTo(int newPosition, Instant now) {
        if (newPosition != position) {
            this.position = newPosition;
            this.updatedAt = now;
        }
    }
}

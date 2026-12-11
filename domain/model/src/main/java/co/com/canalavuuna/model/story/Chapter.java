package co.com.canalavuuna.model.story;

import co.com.canalavuuna.model.AggregateRoot;
import co.com.canalavuuna.model.story.exceptions.ChapterVersionConflictException;
import co.com.canalavuuna.model.story.exceptions.EmptyChapterException;
import co.com.canalavuuna.model.story.exceptions.ScheduleInPastException;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * Capitulo de un libro. Se publica con una fecha ({@code publishAt}): ahora, en el futuro (programado) o ninguna
 * (borrador). {@code version} sube con cada edicion del texto y evita que una pestaña vieja pise lo guardado en otra.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Chapter extends AggregateRoot {

    private final UUID id;
    private final UUID bookId;
    private String title;
    private String slug;
    private String content;
    private int wordCount;
    private int position;
    private Instant publishAt;
    private int version;
    private final Instant createdAt;
    private Instant updatedAt;

    public static Chapter create(UUID id, UUID bookId, ChapterDraft draft, int position, Instant now) {
        return Chapter.builder().id(id).bookId(bookId).title(draft.title()).slug(draft.slug())
                .content(draft.content()).wordCount(draft.wordCount()).position(position).version(1)
                .createdAt(now).updatedAt(now).build();
    }

    public ChapterStatus statusAt(Instant now) {
        return ChapterStatus.of(publishAt, now);
    }

    /** Guarda el texto si {@code expectedVersion} es la actual (si no, alguien guardo despues de abrirlo). */
    public void edit(ChapterDraft draft, int expectedVersion, Instant now) {
        if (expectedVersion != version) {
            throw new ChapterVersionConflictException();
        }
        if (publishAt != null && draft.wordCount() == 0) {
            throw new EmptyChapterException();
        }
        this.title = draft.title();
        this.slug = draft.slug();
        this.content = draft.content();
        this.wordCount = draft.wordCount();
        this.version++;
        this.updatedAt = now;
    }

    public void publishNow(Instant now) {
        requireText();
        // Si ya estaba publicado, conserva su fecha original (no "salta" al final de las novedades).
        if (statusAt(now) != ChapterStatus.PUBLISHED) {
            this.publishAt = now;
        }
        this.updatedAt = now;
    }

    public void schedule(Instant at, Instant now) {
        requireText();
        if (at == null || !at.isAfter(now)) {
            throw new ScheduleInPastException();
        }
        this.publishAt = at;
        this.updatedAt = now;
    }

    public void unpublish(Instant now) {
        this.publishAt = null;
        this.updatedAt = now;
    }

    public void moveTo(int newPosition, Instant now) {
        if (newPosition != position) {
            this.position = newPosition;
            this.updatedAt = now;
        }
    }

    private void requireText() {
        if (wordCount == 0) {
            throw new EmptyChapterException();
        }
    }
}

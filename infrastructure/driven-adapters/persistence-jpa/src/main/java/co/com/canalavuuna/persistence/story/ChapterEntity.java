package co.com.canalavuuna.persistence.story;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "stories", name = "chapter")
@Getter
@Setter
@NoArgsConstructor
public class ChapterEntity {

    @Id
    private UUID id;

    @Column(name = "book_id", nullable = false, updatable = false)
    private UUID bookId;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "slug", nullable = false, length = 80)
    private String slug;

    @Column(name = "content", nullable = false, columnDefinition = "text")
    private String content;

    @Column(name = "word_count", nullable = false)
    private int wordCount;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "publish_at")
    private Instant publishAt;

    /** Lo escribe solo el job de anuncios ({@code markAnnounced}): {@code save} conserva el valor que ya tenia. */
    @Column(name = "announced_at")
    private Instant announcedAt;

    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

package co.com.canalavuuna.persistence.adaptation;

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
@Table(schema = "adaptation", name = "chapter_adaptation")
@Getter
@Setter
@NoArgsConstructor
public class ChapterAdaptationEntity {

    @Id
    private UUID id;

    /** Sin FK: el capitulo vive en otro esquema (stories). */
    @Column(name = "chapter_id", nullable = false, updatable = false)
    private UUID chapterId;

    @Column(name = "target_locale", nullable = false, updatable = false, length = 10)
    private String targetLocale;

    @Column(name = "current_revision_id")
    private UUID currentRevisionId;

    @Column(name = "published_revision_id")
    private UUID publishedRevisionId;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "lock_version", nullable = false)
    private int lockVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

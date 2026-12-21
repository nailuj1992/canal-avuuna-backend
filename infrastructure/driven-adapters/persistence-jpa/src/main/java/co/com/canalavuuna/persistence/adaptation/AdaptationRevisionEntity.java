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
@Table(schema = "adaptation", name = "revision")
@Getter
@Setter
@NoArgsConstructor
public class AdaptationRevisionEntity {

    @Id
    private UUID id;

    @Column(name = "adaptation_id", nullable = false, updatable = false)
    private UUID adaptationId;

    @Column(name = "number", nullable = false, updatable = false)
    private int number;

    @Column(name = "source_version", nullable = false, updatable = false)
    private int sourceVersion;

    @Column(name = "source_title", nullable = false, updatable = false, length = 150)
    private String sourceTitle;

    @Column(name = "source_content", nullable = false, updatable = false, columnDefinition = "text")
    private String sourceContent;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "content", nullable = false, columnDefinition = "text")
    private String content;

    @Column(name = "word_count", nullable = false)
    private int wordCount;

    @Column(name = "origin", nullable = false, updatable = false, length = 10)
    private String origin;

    @Column(name = "status", nullable = false, length = 12)
    private String status;

    @Column(name = "generation_id", updatable = false)
    private UUID generationId;

    @Column(name = "base_revision_id", updatable = false)
    private UUID baseRevisionId;

    @Column(name = "edit_version", nullable = false)
    private int editVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;
}

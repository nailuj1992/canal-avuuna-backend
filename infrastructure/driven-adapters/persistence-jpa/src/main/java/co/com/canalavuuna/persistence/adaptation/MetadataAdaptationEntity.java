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
@Table(schema = "adaptation", name = "metadata_adaptation")
@Getter
@Setter
@NoArgsConstructor
public class MetadataAdaptationEntity {

    @Id
    private UUID id;

    @Column(name = "entity_type", nullable = false, updatable = false, length = 10)
    private String entityType;

    /** Sin FK: el relato o libro vive en otro esquema (stories). */
    @Column(name = "entity_id", nullable = false, updatable = false)
    private UUID entityId;

    @Column(name = "target_locale", nullable = false, updatable = false, length = 10)
    private String targetLocale;

    @Column(name = "proposed_source_title", length = 150)
    private String proposedSourceTitle;

    @Column(name = "proposed_source_description", length = 1000)
    private String proposedSourceDescription;

    @Column(name = "proposed_title", length = 150)
    private String proposedTitle;

    @Column(name = "proposed_description", length = 1000)
    private String proposedDescription;

    @Column(name = "proposed_origin", length = 10)
    private String proposedOrigin;

    @Column(name = "proposed_at")
    private Instant proposedAt;

    @Column(name = "published_source_title", length = 150)
    private String publishedSourceTitle;

    @Column(name = "published_source_description", length = 1000)
    private String publishedSourceDescription;

    @Column(name = "published_title", length = 150)
    private String publishedTitle;

    @Column(name = "published_description", length = 1000)
    private String publishedDescription;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "lock_version", nullable = false)
    private int lockVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

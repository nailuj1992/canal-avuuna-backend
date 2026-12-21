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
@Table(schema = "adaptation", name = "glossary_term")
@Getter
@Setter
@NoArgsConstructor
public class GlossaryTermEntity {

    @Id
    private UUID id;

    @Column(name = "source_locale", nullable = false, length = 10)
    private String sourceLocale;

    @Column(name = "target_locale", nullable = false, length = 10)
    private String targetLocale;

    @Column(name = "source_term", nullable = false, length = 120)
    private String sourceTerm;

    @Column(name = "target_term", nullable = false, length = 120)
    private String targetTerm;

    @Column(name = "treatment", nullable = false, length = 20)
    private String treatment;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

package co.com.canalavuuna.persistence.adaptation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(schema = "adaptation", name = "generation")
@Getter
@Setter
@NoArgsConstructor
public class AdaptationGenerationEntity {

    @Id
    private UUID id;

    @Column(name = "adaptation_id", nullable = false, updatable = false)
    private UUID adaptationId;

    @Column(name = "source_version", nullable = false)
    private int sourceVersion;

    @Column(name = "base_revision_id", updatable = false)
    private UUID baseRevisionId;

    @Column(name = "reuse_unchanged", nullable = false, updatable = false)
    private boolean reuseUnchanged;

    @Column(name = "provider", nullable = false, updatable = false, length = 40)
    private String provider;

    @Column(name = "model", nullable = false, length = 80)
    private String model;

    @Column(name = "prompt_version", nullable = false, updatable = false, length = 20)
    private String promptVersion;

    @Column(name = "status", nullable = false, length = 12)
    private String status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "segments_total", nullable = false)
    private int segmentsTotal;

    @Column(name = "segments_done", nullable = false)
    private int segmentsDone;

    @Column(name = "segments_reused", nullable = false)
    private int segmentsReused;

    @Column(name = "source_words", nullable = false)
    private int sourceWords;

    @Column(name = "input_tokens", nullable = false)
    private int inputTokens;

    @Column(name = "output_tokens", nullable = false)
    private int outputTokens;

    @Column(name = "estimated_cost", nullable = false, precision = 12, scale = 6)
    private BigDecimal estimatedCost;

    @Column(name = "revision_id")
    private UUID revisionId;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;
}

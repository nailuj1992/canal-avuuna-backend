package co.com.canalavuuna.model.adaptation;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Un intento de generacion con IA (no es una version editorial: su resultado, si lo hay, es una propuesta). Registra
 * proveedor, modelo, version de las instrucciones, consumo y errores, para saber de donde sale cada texto y cuanto
 * costo.
 */
@Getter
@Builder(toBuilder = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class AdaptationGeneration {

    /** Mensajes de error guardados como mucho de este largo (sin datos sensibles). */
    public static final int MAX_ERROR = 500;

    private final UUID id;
    private final UUID adaptationId;
    private int sourceVersion;
    private final UUID baseRevisionId;
    private final boolean reuseUnchanged;
    private final String provider;
    /** El modelo configurado al pedirla; se sustituye por el que informa el proveedor en cada respuesta. */
    private String model;
    private final String promptVersion;
    private GenerationStatus status;
    private int attempts;
    private int segmentsTotal;
    private int segmentsDone;
    private int segmentsReused;
    /** Palabras del original adaptado (para el coste por palabra). */
    private int sourceWords;
    private int inputTokens;
    private int outputTokens;
    private BigDecimal estimatedCost;
    private UUID revisionId;
    private String errorMessage;
    private final Instant createdAt;
    private Instant startedAt;
    private Instant completedAt;

    public static AdaptationGeneration queue(UUID id, UUID adaptationId, int sourceVersion, UUID baseRevisionId,
                                             boolean reuseUnchanged, String provider, String model,
                                             String promptVersion, Instant now) {
        return AdaptationGeneration.builder().id(id).adaptationId(adaptationId).sourceVersion(sourceVersion)
                .baseRevisionId(baseRevisionId).reuseUnchanged(reuseUnchanged).provider(provider).model(model)
                .promptVersion(promptVersion).status(GenerationStatus.QUEUED).estimatedCost(BigDecimal.ZERO)
                .createdAt(now).build();
    }

    /** Empieza sobre la version ACTUAL del original (puede haber cambiado desde que se pidio). */
    public void start(int currentSourceVersion, int words, int totalSegments, int reused, Instant now) {
        this.status = GenerationStatus.RUNNING;
        this.sourceVersion = currentSourceVersion;
        this.sourceWords = Math.max(0, words);
        this.segmentsTotal = totalSegments;
        this.segmentsReused = reused;
        this.segmentsDone = reused;
        this.startedAt = now;
    }

    /** Una llamada respondida: modelo que la atendio, tokens y coste estimado se acumulan. */
    public void recordCall(String respondingModel, int input, int output, BigDecimal cost) {
        this.attempts++;
        if (respondingModel != null && !respondingModel.isBlank()) {
            this.model = respondingModel.length() > 80 ? respondingModel.substring(0, 80) : respondingModel;
        }
        this.inputTokens += Math.max(0, input);
        this.outputTokens += Math.max(0, output);
        this.estimatedCost = this.estimatedCost.add(cost == null ? BigDecimal.ZERO : cost);
    }

    public void recordFailedCall() {
        this.attempts++;
    }

    public void progress(int done) {
        this.segmentsDone = Math.min(segmentsTotal, done);
    }

    public void succeed(UUID revision, Instant now) {
        this.status = GenerationStatus.SUCCEEDED;
        this.revisionId = revision;
        this.segmentsDone = segmentsTotal;
        this.completedAt = now;
    }

    public void fail(String message, Instant now) {
        this.status = GenerationStatus.FAILED;
        String text = message == null || message.isBlank() ? "unknown error" : message.strip();
        this.errorMessage = text.length() > MAX_ERROR ? text.substring(0, MAX_ERROR) : text;
        this.completedAt = now;
    }
}

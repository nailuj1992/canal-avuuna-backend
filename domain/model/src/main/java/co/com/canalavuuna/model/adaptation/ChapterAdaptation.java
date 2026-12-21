package co.com.canalavuuna.model.adaptation;

import co.com.canalavuuna.model.AggregateRoot;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * Adaptacion de un capitulo (el original, en español) a otro idioma. No duplica el capitulo: lo referencia y guarda
 * sus versiones editoriales aparte ({@link AdaptationRevision}). {@code currentRevisionId} es la version vigente
 * (aprobada); {@code publishedRevisionId} la que ven los lectores. Aprobar no publica: publicar es otra accion.
 * {@code lockVersion} sube con cada cambio y evita que dos administradores se pisen.
 */
@Getter
@Builder(toBuilder = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class ChapterAdaptation extends AggregateRoot {

    private final UUID id;
    private final UUID chapterId;
    private final String targetLocale;
    private UUID currentRevisionId;
    private UUID publishedRevisionId;
    private Instant publishedAt;
    private int lockVersion;
    private final Instant createdAt;
    private Instant updatedAt;

    public static ChapterAdaptation create(UUID id, UUID chapterId, String targetLocale, Instant now) {
        return ChapterAdaptation.builder().id(id).chapterId(chapterId)
                .targetLocale(AdaptationLocale.target(targetLocale)).lockVersion(0).createdAt(now).updatedAt(now)
                .build();
    }

    /**
     * La version aprobada pasa a ser la vigente. Una propuesta basada en un original mas antiguo que la vigente no
     * puede sustituirla (una generacion vieja que termina tarde nunca pisa una adaptacion mas reciente).
     */
    public void approve(AdaptationRevision revision, AdaptationRevision current, Instant now) {
        if (!revision.getAdaptationId().equals(id)) {
            throw AdaptationException.notFound();
        }
        if (current != null && revision.getSourceVersion() < current.getSourceVersion()) {
            throw AdaptationException.staleProposal();
        }
        revision.approve(now);
        this.currentRevisionId = revision.getId();
        touch(now);
    }

    /** Publica la version vigente. Solo se publica algo aprobado. Conserva la fecha de la primera publicacion. */
    public void publish(Instant now) {
        if (currentRevisionId == null) {
            throw AdaptationException.wrongState("approve a version before publishing");
        }
        this.publishedRevisionId = currentRevisionId;
        if (publishedAt == null) {
            this.publishedAt = now;
        }
        touch(now);
    }

    /** Deja de mostrarse a los lectores (el español no cambia). */
    public void unpublish(Instant now) {
        if (publishedRevisionId == null) {
            throw AdaptationException.wrongState("not published");
        }
        this.publishedRevisionId = null;
        this.publishedAt = null;
        touch(now);
    }

    public boolean isPublished() {
        return publishedRevisionId != null;
    }

    private void touch(Instant now) {
        this.lockVersion++;
        this.updatedAt = now;
    }
}

package co.com.canalavuuna.model.adaptation;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * Titulo y descripcion de un relato o libro en otro idioma. Guarda una propuesta en revision (de la IA o escrita a
 * mano) y lo publicado, cada uno con el original español del que deriva. La IA solo llega a la propuesta: publicar la
 * propuesta es siempre una accion del administrador, y el original español nunca se modifica.
 */
@Getter
@Builder(toBuilder = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class MetadataAdaptation {

    private final UUID id;
    private final MetadataKind kind;
    private final UUID entityId;
    private final String targetLocale;
    private MetadataText proposedSource;
    private MetadataText proposed;
    private RevisionOrigin proposedOrigin;
    private Instant proposedAt;
    private MetadataText publishedSource;
    private MetadataText published;
    private Instant publishedAt;
    private int lockVersion;
    private final Instant createdAt;
    private Instant updatedAt;

    public static MetadataAdaptation create(UUID id, MetadataKind kind, UUID entityId, String targetLocale,
                                            Instant now) {
        return MetadataAdaptation.builder().id(id).kind(kind).entityId(entityId).targetLocale(targetLocale)
                .createdAt(now).updatedAt(now).build();
    }

    public boolean hasProposal() {
        return proposed != null;
    }

    public boolean isPublished() {
        return published != null;
    }

    /** El original cambio despues de publicar la traduccion (se sigue mostrando lo publicado, marcado). */
    public boolean isPublishedOutdated(MetadataText currentSource) {
        return isPublished() && !publishedSource.sameAs(currentSource);
    }

    /** La propuesta se hizo sobre un original que ya cambio. */
    public boolean isProposalOutdated(MetadataText currentSource) {
        return hasProposal() && !proposedSource.sameAs(currentSource);
    }

    /** Nueva propuesta (reemplaza la anterior sin revisar). */
    public void propose(MetadataText source, MetadataText text, RevisionOrigin origin, Instant now) {
        this.proposedSource = source;
        this.proposed = text;
        this.proposedOrigin = origin;
        this.proposedAt = now;
        touch(now);
    }

    public void discardProposal(Instant now) {
        this.proposedSource = null;
        this.proposed = null;
        this.proposedOrigin = null;
        this.proposedAt = null;
        touch(now);
    }

    /** Publica la propuesta revisada: pasa a ser lo que ven los lectores. */
    public void publishProposal(Instant now) {
        this.publishedSource = proposedSource;
        this.published = proposed;
        this.publishedAt = now;
        this.proposedSource = null;
        this.proposed = null;
        this.proposedOrigin = null;
        this.proposedAt = null;
        touch(now);
    }

    public void unpublish(Instant now) {
        this.publishedSource = null;
        this.published = null;
        this.publishedAt = null;
        touch(now);
    }

    private void touch(Instant now) {
        this.lockVersion++;
        this.updatedAt = now;
    }
}

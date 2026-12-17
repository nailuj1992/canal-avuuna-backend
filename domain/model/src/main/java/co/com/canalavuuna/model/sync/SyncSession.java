package co.com.canalavuuna.model.sync;

import co.com.canalavuuna.model.story.StoryText;
import co.com.canalavuuna.model.sync.exceptions.SyncException;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Una sincronizacion de un documento con un relato (existente, o uno nuevo con {@code newStoryTitle}). Guarda lo
 * extraido del documento por partes, el analisis y las decisiones; nada cambia en los relatos hasta aplicarla.
 */
@Getter
@Builder(toBuilder = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SyncSession {

    /** Sin actividad durante este tiempo, la sesion caduca y se purga. */
    public static final Duration TIME_TO_LIVE = Duration.ofHours(48);

    private final UUID id;
    private final UUID storyId;
    private final String newStoryTitle;
    private final SyncSource source;
    private SyncStatus status;
    private int blockCount;
    private long textLength;
    private int nextChunk;
    private int imageCount;
    private long imageBytes;
    /** Revision del relato al analizar (null antes de analizar o si el relato es nuevo). */
    private Long baseRevision;
    /** El administrador acepto aplicar el orden del documento (por defecto no: nunca se reorganiza sin pedirlo). */
    private boolean applyOrder;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant expiresAt;

    public static SyncSession create(UUID id, UUID storyId, String newStoryTitle, SyncSource source, Instant now) {
        String title = null;
        if (storyId == null) {
            title = StoryText.title(newStoryTitle);
        }
        return SyncSession.builder().id(id).storyId(storyId).newStoryTitle(title).source(source)
                .status(SyncStatus.UPLOADING).createdAt(now).updatedAt(now).expiresAt(now.plus(TIME_TO_LIVE)).build();
    }

    public boolean isNewStory() {
        return storyId == null;
    }

    /**
     * Acepta la parte {@code chunk} del documento. Devuelve false si ya se habia recibido (reintento: no cambia nada).
     */
    public boolean acceptChunk(int chunk, int firstSeq, int blocks, long text, ManuscriptLimits limits, Instant now) {
        requireStatus(SyncStatus.UPLOADING);
        if (chunk < nextChunk) {
            return false;
        }
        if (chunk != nextChunk || firstSeq != blockCount) {
            throw SyncException.wrongStep("expected part " + nextChunk + " starting at block " + blockCount);
        }
        if ((long) blockCount + blocks > limits.maxBlocks() || textLength + text > limits.maxTextLength()) {
            throw SyncException.limitExceeded("the document has too many paragraphs or too much text");
        }
        blockCount += blocks;
        textLength += text;
        nextChunk++;
        touch(now);
        return true;
    }

    /** Una imagen nueva de {@code size} bytes. */
    public void acceptImage(int size, ManuscriptLimits limits, Instant now) {
        requireStatus(SyncStatus.UPLOADING);
        if (imageCount + 1 > limits.maxImages() || imageBytes + size > limits.maxTotalImageBytes()) {
            throw SyncException.limitExceeded("the document has too many images");
        }
        imageCount++;
        imageBytes += size;
        touch(now);
    }

    public void markAnalyzed(Long revision, Instant now) {
        if (!status.isOpen()) {
            throw wrongStep(null);
        }
        if (blockCount == 0) {
            throw SyncException.wrongStep("the document has not been sent");
        }
        status = SyncStatus.ANALYZED;
        baseRevision = revision;
        touch(now);
    }

    /** Acepta (o deja de aceptar) que se aplique el orden del documento. */
    public void acceptOrder(boolean accept, Instant now) {
        requireStatus(SyncStatus.ANALYZED);
        applyOrder = accept;
        touch(now);
    }

    public void markApplied(Instant now) {
        requireStatus(SyncStatus.ANALYZED);
        status = SyncStatus.APPLIED;
        touch(now);
    }

    public void cancel(Instant now) {
        if (!status.isOpen()) {
            throw wrongStep(null);
        }
        status = SyncStatus.CANCELLED;
        touch(now);
    }

    public void requireStatus(SyncStatus expected) {
        if (status != expected) {
            throw wrongStep(expected);
        }
    }

    private SyncException wrongStep(SyncStatus expected) {
        return SyncException.wrongStep("the sync is " + status + (expected == null ? "" : ", expected " + expected));
    }

    public void touch(Instant now) {
        updatedAt = now;
        expiresAt = now.plus(TIME_TO_LIVE);
    }
}

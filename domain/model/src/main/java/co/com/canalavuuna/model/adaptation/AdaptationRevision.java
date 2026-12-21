package co.com.canalavuuna.model.adaptation;

import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * Una version editorial de una adaptacion: una propuesta de la IA o un borrador del administrador. Guarda de que
 * version del original deriva ({@code sourceVersion}) y ese original ({@code sourceTitle}/{@code sourceContent}).
 * Solo una propuesta ({@link RevisionStatus#PROPOSED}) se edita, y solo con su {@code editVersion} vigente.
 */
@Getter
@Builder(toBuilder = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class AdaptationRevision {

    /** Igual que un capitulo: ~1 MB de JSON. */
    public static final int MAX_CONTENT = 1_000_000;
    public static final int MAX_TITLE = 150;

    private final UUID id;
    private final UUID adaptationId;
    private final int number;
    private final int sourceVersion;
    private final String sourceTitle;
    private final String sourceContent;
    private String title;
    private String content;
    private int wordCount;
    private final RevisionOrigin origin;
    private RevisionStatus status;
    private final UUID generationId;
    private final UUID baseRevisionId;
    private int editVersion;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant reviewedAt;

    /** Nueva propuesta. {@code number} lo asigna el repositorio (siguiente de la adaptacion). */
    public static AdaptationRevision propose(UUID id, UUID adaptationId, SourceSnapshot source, String title,
                                             String content, int wordCount, RevisionOrigin origin, UUID generationId,
                                             UUID baseRevisionId, Instant now) {
        checkText(title, content, wordCount);
        return AdaptationRevision.builder().id(id).adaptationId(adaptationId).number(0)
                .sourceVersion(source.version()).sourceTitle(source.title()).sourceContent(source.content())
                .title(title.strip()).content(content).wordCount(wordCount).origin(origin)
                .status(RevisionStatus.PROPOSED).generationId(generationId).baseRevisionId(baseRevisionId)
                .editVersion(1).createdAt(now).updatedAt(now).build();
    }

    /** Edicion manual de una propuesta. El original nunca se toca: solo el texto adaptado. */
    public void edit(String newTitle, String newContent, int newWordCount, int expectedEditVersion, Instant now) {
        requireProposed();
        if (expectedEditVersion != editVersion) {
            throw AdaptationException.conflict();
        }
        checkText(newTitle, newContent, newWordCount);
        this.title = newTitle.strip();
        this.content = newContent;
        this.wordCount = newWordCount;
        this.editVersion++;
        this.updatedAt = now;
    }

    void approve(Instant now) {
        requireProposed();
        if (wordCount == 0) {
            throw AdaptationException.wrongState("an empty adaptation cannot be approved");
        }
        this.status = RevisionStatus.APPROVED;
        this.reviewedAt = now;
        this.updatedAt = now;
    }

    public void discard(Instant now) {
        requireProposed();
        this.status = RevisionStatus.DISCARDED;
        this.reviewedAt = now;
        this.updatedAt = now;
    }

    /** La propuesta deriva de un original anterior al actual. */
    public boolean isBehind(int chapterVersion) {
        return sourceVersion < chapterVersion;
    }

    private void requireProposed() {
        if (status != RevisionStatus.PROPOSED) {
            throw AdaptationException.wrongState("only a pending proposal can change (this one is " + status + ")");
        }
    }

    private static void checkText(String title, String content, int wordCount) {
        if (title == null || title.isBlank() || title.strip().length() > MAX_TITLE) {
            throw AdaptationException.invalid("title is required and must be at most " + MAX_TITLE + " characters");
        }
        if (content == null || content.isBlank() || content.length() > MAX_CONTENT) {
            throw AdaptationException.invalid("content is required and must be at most " + MAX_CONTENT + " characters");
        }
        if (wordCount < 0) {
            throw AdaptationException.invalid("wordCount cannot be negative");
        }
    }
}

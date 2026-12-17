package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.image.ImageFormat;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.exceptions.StoryNotFoundException;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;
import co.com.canalavuuna.model.sync.ChapterComparison;
import co.com.canalavuuna.model.sync.ChapterDraftContent;
import co.com.canalavuuna.model.sync.ItemKind;
import co.com.canalavuuna.model.sync.ManuscriptBlock;
import co.com.canalavuuna.model.sync.ManuscriptLimits;
import co.com.canalavuuna.model.sync.StagedImage;
import co.com.canalavuuna.model.sync.SyncAnalysis;
import co.com.canalavuuna.model.sync.SyncItem;
import co.com.canalavuuna.model.sync.SyncSession;
import co.com.canalavuuna.model.sync.SyncSettings;
import co.com.canalavuuna.model.sync.SyncSource;
import co.com.canalavuuna.model.sync.SyncStatus;
import co.com.canalavuuna.model.sync.SyncView;
import co.com.canalavuuna.model.sync.exceptions.SyncException;
import co.com.canalavuuna.model.sync.gateways.SyncSessionRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Sesiones de sincronizacion: crearlas, recibir el documento extraido por partes y sus imagenes (validando cada parte de
 * nuevo), consultarlas y cancelarlas. Nada de esto toca los relatos.
 */
public class ManageSyncSessionsUseCase {

    private static final int RECENT = 10;
    private static final int HISTORY = 100;

    private final SyncSessionRepository sessions;
    private final StoryRepository stories;
    private final ChapterRepository chapters;
    private final IdGenerator ids;
    private final SyncSettings settings;
    private final Clock clock;

    public ManageSyncSessionsUseCase(SyncSessionRepository sessions, StoryRepository stories,
                                     ChapterRepository chapters, IdGenerator ids, SyncSettings settings, Clock clock) {
        this.sessions = sessions;
        this.stories = stories;
        this.chapters = chapters;
        this.ids = ids;
        this.settings = settings;
        this.clock = clock;
    }

    /** Con un relato existente ({@code storyId}) o para crear uno nuevo ({@code newStoryTitle}). */
    public SyncSession create(UUID storyId, String newStoryTitle, SyncSource source) {
        Instant now = clock.instant();
        if (storyId != null) {
            stories.findById(storyId).orElseThrow(StoryNotFoundException::new);
        }
        if (sessions.countOpen(now) >= settings.limits().maxOpenSessions()) {
            throw SyncException.tooManySessions();
        }
        SyncSession session = SyncSession.create(ids.newId(), storyId, newStoryTitle, source, now);
        sessions.save(session);
        return session;
    }

    /** Parte {@code chunk} del documento, con los bloques desde {@code firstSeq}. Reenviar una parte no hace nada. */
    public SyncSession appendChunk(UUID sessionId, int chunk, int firstSeq, List<ManuscriptBlock> blocks) {
        SyncSession session = open(sessionId);
        ManuscriptLimits limits = settings.limits();
        long text = limits.check(blocks, firstSeq);
        if (session.acceptChunk(chunk, firstSeq, blocks.size(), text, limits, clock.instant())) {
            sessions.saveChunk(sessionId, chunk, blocks);
            sessions.save(session);
        }
        return session;
    }

    /**
     * Una imagen del documento. El back calcula su huella y detecta su formato por su contenido: si no coincide con
     * la huella declarada, o no es JPEG, PNG, WebP o GIF, se rechaza.
     */
    public SyncSession stageImage(UUID sessionId, String declaredSha256, byte[] data) {
        SyncSession session = open(sessionId);
        session.requireStatus(SyncStatus.UPLOADING);
        if (!ManuscriptLimits.isSha256(declaredSha256)) {
            throw SyncException.invalidImage("invalid fingerprint");
        }
        if (data == null || data.length == 0 || data.length > settings.limits().maxImageBytes()) {
            throw SyncException.invalidImage("size");
        }
        ImageFormat format = ImageFormat.detect(data).orElseThrow(() -> SyncException.invalidImage("format"));
        if (!Hashes.sha256(data).equals(declaredSha256)) {
            throw SyncException.invalidImage("fingerprint mismatch");
        }
        if (sessions.imageTypes(sessionId).containsKey(declaredSha256)) {
            return session;
        }
        session.acceptImage(data.length, settings.limits(), clock.instant());
        sessions.saveImage(sessionId, new StagedImage(declaredSha256, format.contentType(), data));
        sessions.save(session);
        return session;
    }

    public SyncView get(UUID sessionId) {
        SyncSession session = sessions.findById(sessionId).orElseThrow(SyncException::notFound);
        return new SyncView(session, sessions.findAnalysis(sessionId).orElse(null),
                sessions.findReport(sessionId).orElse(null));
    }

    /** Limites que el navegador debe respetar al extraer y enviar el documento (el back los vuelve a comprobar). */
    public ManuscriptLimits limits() {
        return settings.limits();
    }

    public List<SyncSession> recent() {
        return sessions.findRecent(RECENT);
    }

    /** Historial de sincronizaciones aplicadas (de un relato, o de cualquiera con null), la mas reciente primero. */
    public List<SyncView> history(UUID storyId) {
        return sessions.findHistory(storyId, HISTORY);
    }

    /** Texto del documento y de la web de un capitulo, para compararlos. */
    public ChapterComparison compare(UUID sessionId, String itemKey) {
        SyncSession session = sessions.findById(sessionId).orElseThrow(SyncException::notFound);
        session.requireStatus(SyncStatus.ANALYZED);
        SyncAnalysis analysis = sessions.findAnalysis(sessionId).orElseThrow(SyncException::notFound);
        SyncItem item = analysis.items().stream().filter(i -> i.key().equals(itemKey) && i.kind() == ItemKind.CHAPTER)
                .findFirst().orElseThrow(SyncException::notFound);
        ChapterDraftContent draft = sessions.findDraft(sessionId, itemKey).orElse(null);
        Chapter current = item.targetId() == null ? null : chapters.findById(item.targetId()).orElse(null);
        if (draft == null && current == null) {
            throw SyncException.notFound();
        }
        return new ChapterComparison(itemKey, draft == null ? null : draft.title(),
                draft == null ? null : draft.content(), current == null ? null : current.getTitle(),
                current == null ? null : current.getContent());
    }

    /** Cancela sin tocar nada de los relatos y borra lo recibido del documento. */
    public SyncSession cancel(UUID sessionId) {
        SyncSession session = sessions.findById(sessionId).orElseThrow(SyncException::notFound);
        session.cancel(clock.instant());
        sessions.save(session);
        sessions.purgeData(sessionId);
        return session;
    }

    private SyncSession open(UUID sessionId) {
        SyncSession session = sessions.findById(sessionId).orElseThrow(SyncException::notFound);
        if (!session.getStatus().isOpen() || session.getExpiresAt().isBefore(clock.instant())) {
            throw SyncException.wrongStep("the sync is closed or expired");
        }
        return session;
    }
}

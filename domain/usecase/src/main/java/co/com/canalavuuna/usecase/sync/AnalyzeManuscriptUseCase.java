package co.com.canalavuuna.usecase.sync;

import co.com.canalavuuna.model.image.gateways.ImageStorage;
import co.com.canalavuuna.model.image.gateways.StoryImageRepository;
import co.com.canalavuuna.model.story.ChapterDraft;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.sync.ChapterDraftContent;
import co.com.canalavuuna.model.sync.DetectedOutline;
import co.com.canalavuuna.model.sync.ItemKind;
import co.com.canalavuuna.model.sync.ItemStatus;
import co.com.canalavuuna.model.sync.RenderedContent;
import co.com.canalavuuna.model.sync.StructureOverride;
import co.com.canalavuuna.model.sync.SyncAnalysis;
import co.com.canalavuuna.model.sync.SyncDecision;
import co.com.canalavuuna.model.sync.SyncItem;
import co.com.canalavuuna.model.sync.SyncNotice;
import co.com.canalavuuna.model.sync.SyncSession;
import co.com.canalavuuna.model.sync.SyncSettings;
import co.com.canalavuuna.model.sync.SyncStatus;
import co.com.canalavuuna.model.sync.exceptions.SyncException;
import co.com.canalavuuna.model.sync.gateways.RichTextCodec;
import co.com.canalavuuna.model.sync.gateways.SyncPlanWriter;
import co.com.canalavuuna.model.sync.gateways.SyncSessionRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Analiza el documento recibido: detecta su estructura, convierte cada capitulo al formato del editor y lo compara con
 * el relato. Tambien recibe las decisiones del administrador (excluir, emparejar, crear como nuevo) y vuelve a
 * comparar con el estado actual. Nada de esto cambia los relatos.
 */
public class AnalyzeManuscriptUseCase {

    private static final int FLUSH_EVERY = 50;

    private final SyncSessionRepository sessions;
    private final RichTextCodec codec;
    private final SyncSettings settings;
    private final Clock clock;
    private final SyncImages images;
    private final SyncComparer comparer;

    public AnalyzeManuscriptUseCase(SyncSessionRepository sessions, BookRepository books, ChapterRepository chapters,
                                    RichTextCodec codec, SyncPlanWriter writer, ImageStorage storage,
                                    StoryImageRepository storyImages, SyncSettings settings, Clock clock) {
        this.sessions = sessions;
        this.codec = codec;
        this.settings = settings;
        this.clock = clock;
        this.images = new SyncImages(storage, storyImages);
        this.comparer = new SyncComparer(books, chapters, codec, writer, settings);
    }

    /**
     * Analiza (o vuelve a analizar) el documento. Con {@code overrides} el administrador corrige que parrafos son
     * comienzos de capitulo (null = mantener los anteriores). Las decisiones anteriores se descartan: los elementos
     * pueden haber cambiado.
     */
    public SyncAnalysis analyze(UUID sessionId, List<StructureOverride> overrides) {
        SyncSession session = sessions.findById(sessionId).orElseThrow(SyncException::notFound);
        Instant now = clock.instant();
        if (!session.getStatus().isOpen() || session.getExpiresAt().isBefore(now)) {
            throw SyncException.wrongStep("the sync is closed or expired");
        }
        if (session.getBlockCount() == 0) {
            throw SyncException.wrongStep("the document has not been sent");
        }
        List<StructureOverride> structure = overrides;
        if (structure != null) {
            validate(structure, session.getBlockCount());
            sessions.saveOverrides(sessionId, structure);
        } else {
            structure = sessions.findOverrides(sessionId);
        }

        Map<String, SyncImages.Planned> planned = images.plan(sessions.imageTypes(sessionId));
        String prefix = images.prefix();
        Map<String, List<SyncNotice>> renderNotices = new HashMap<>();
        List<ChapterDraftContent> buffer = new ArrayList<>();
        sessions.deleteDrafts(sessionId);
        StructureDetector detector = new StructureDetector(settings.detection());
        DetectedOutline outline = detector.detect(consumer -> sessions.forEachBlock(sessionId, consumer), structure,
                settings.limits().maxChapters(), (sectionKey, chapter, blocks) -> {
                    RenderedContent rendered = codec.render(blocks, sha -> {
                        SyncImages.Planned image = planned.get(sha);
                        return image == null ? null : image.url();
                    }, prefix);
                    List<SyncNotice> notices = new ArrayList<>(rendered.notices());
                    if (rendered.json().length() > ChapterDraft.MAX_CONTENT) {
                        notices.add(SyncNotice.error("CONTENT_TOO_LONG", String.valueOf(rendered.json().length())));
                    }
                    if (!notices.isEmpty()) {
                        renderNotices.put(chapter.key(), notices);
                    }
                    String hash = Hashes.sha256(codec.inspect(rendered.json()).canonical());
                    buffer.add(new ChapterDraftContent(chapter.key(), chapter.title(), rendered.wordCount(),
                            rendered.json(), rendered.plainText(), hash, List.copyOf(rendered.imageSources())));
                    if (buffer.size() >= FLUSH_EVERY) {
                        sessions.saveDrafts(sessionId, buffer);
                        buffer.clear();
                    }
                });
        if (!buffer.isEmpty()) {
            sessions.saveDrafts(sessionId, buffer);
        }
        outline = SyncComparer.withChapterNotices(outline, renderNotices);
        sessions.saveDecisions(sessionId, List.of());
        SyncAnalysis analysis = comparer.compare(session.getStoryId(), outline, sessions.findDraftFacts(sessionId),
                List.of(), now);
        return store(session, analysis, now);
    }

    /**
     * Aplica las decisiones del administrador (se suman a las anteriores) y vuelve a comparar con el estado actual del
     * relato.
     */
    public SyncAnalysis decide(UUID sessionId, List<SyncDecision> decisions) {
        SyncSession session = sessions.findById(sessionId).orElseThrow(SyncException::notFound);
        Instant now = clock.instant();
        session.requireStatus(SyncStatus.ANALYZED);
        if (session.getExpiresAt().isBefore(now)) {
            throw SyncException.wrongStep("the sync is expired");
        }
        SyncAnalysis previous = sessions.findAnalysis(sessionId).orElseThrow(SyncException::notFound);
        Map<String, SyncDecision> merged = new LinkedHashMap<>();
        sessions.findDecisions(sessionId).forEach(d -> merged.put(d.itemKey(), d));
        validateDecisions(decisions, previous);
        for (SyncDecision decision : decisions) {
            SyncDecision old = merged.get(decision.itemKey());
            merged.put(decision.itemKey(), old == null ? decision : new SyncDecision(decision.itemKey(),
                    decision.include() != null ? decision.include() : old.include(),
                    decision.matchTo() != null ? decision.matchTo() : old.matchTo(),
                    decision.updateSlug() != null ? decision.updateSlug() : old.updateSlug()));
        }
        List<SyncDecision> all = List.copyOf(merged.values());
        sessions.saveDecisions(sessionId, all);
        SyncAnalysis analysis = comparer.compare(session.getStoryId(), previous.outline(),
                sessions.findDraftFacts(sessionId), all, now);
        return store(session, analysis, now);
    }

    private SyncAnalysis store(SyncSession session, SyncAnalysis analysis, Instant now) {
        sessions.saveAnalysis(session.getId(), analysis);
        session.markAnalyzed(analysis.baseRevision(), now);
        sessions.save(session);
        return analysis;
    }

    private static void validate(List<StructureOverride> overrides, int blockCount) {
        Set<Integer> seen = new HashSet<>();
        for (StructureOverride o : overrides) {
            if (o == null || o.role() == null || o.seq() < 0 || o.seq() >= blockCount || !seen.add(o.seq())) {
                throw SyncException.invalidDecision("invalid structure correction");
            }
        }
    }

    /**
     * Cada decision debe referirse a un elemento del documento; las parejas, a un libro o capitulo del relato del
     * mismo tipo (para capitulos se acepta cualquiera del relato, el comparador comprueba el resto).
     */
    private static void validateDecisions(List<SyncDecision> decisions, SyncAnalysis analysis) {
        Map<String, SyncItem> items = new HashMap<>();
        Map<UUID, ItemKind> targets = new HashMap<>();
        for (SyncItem item : analysis.items()) {
            if (item.status() != ItemStatus.ABSENT) {
                items.put(item.key(), item);
            }
            if (item.targetId() != null) {
                targets.put(item.targetId(), item.kind());
            }
            item.candidates().forEach(c -> targets.putIfAbsent(c.targetId(), item.kind()));
        }
        Set<String> keys = new HashSet<>();
        for (SyncDecision decision : decisions) {
            if (decision == null || decision.itemKey() == null || !keys.add(decision.itemKey())) {
                throw SyncException.invalidDecision("repeated or empty item");
            }
            SyncItem item = items.get(decision.itemKey());
            if (item == null) {
                throw SyncException.invalidDecision("unknown item " + decision.itemKey());
            }
            if (decision.matchTo() != null && !SyncDecision.NEW.equals(decision.matchTo())) {
                UUID target;
                try {
                    target = UUID.fromString(decision.matchTo());
                } catch (IllegalArgumentException e) {
                    throw SyncException.invalidDecision("invalid target");
                }
                if (targets.get(target) != item.kind()) {
                    throw SyncException.invalidDecision("the target is not a " + item.kind() + " of this story");
                }
            }
            if (Boolean.TRUE.equals(decision.updateSlug()) && item.kind() != ItemKind.CHAPTER) {
                throw SyncException.invalidDecision("only chapters change their address");
            }
        }
    }
}

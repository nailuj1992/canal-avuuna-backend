package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationBatch;
import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.AdaptationReply;
import co.com.canalavuuna.model.adaptation.AdaptationRevision;
import co.com.canalavuuna.model.adaptation.AdaptationSettings;
import co.com.canalavuuna.model.adaptation.AdaptationUnit;
import co.com.canalavuuna.model.adaptation.AiCompletion;
import co.com.canalavuuna.model.adaptation.AiPrompt;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;
import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.GlossaryTerm;
import co.com.canalavuuna.model.adaptation.RebuiltDocument;
import co.com.canalavuuna.model.adaptation.RevisionOrigin;
import co.com.canalavuuna.model.adaptation.SegmentedDocument;
import co.com.canalavuuna.model.adaptation.SourceSnapshot;
import co.com.canalavuuna.model.adaptation.StyleGuide;
import co.com.canalavuuna.model.adaptation.exceptions.AiProviderException;
import co.com.canalavuuna.model.adaptation.exceptions.InvalidMarkupException;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationDocumentCodec;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationGenerationRepository;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationRevisionRepository;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationWorker;
import co.com.canalavuuna.model.adaptation.gateways.AiProvider;
import co.com.canalavuuna.model.adaptation.gateways.ChapterAdaptationRepository;
import co.com.canalavuuna.model.adaptation.gateways.GlossaryRepository;
import co.com.canalavuuna.model.adaptation.gateways.StyleGuideRepository;
import co.com.canalavuuna.model.exception.CustomException;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ejecuta una generacion en segundo plano (nunca en la peticion HTTP):
 * <ol>
 *   <li>La reclama (QUEUED -> RUNNING, condicional: un solo trabajador) sobre la version ACTUAL del original.</li>
 *   <li>Parte el original en fragmentos. Si se pidio, reutiliza tal cual la adaptacion vigente de los fragmentos cuyo
 *       original no cambio (conserva las correcciones editoriales y ahorra coste).</li>
 *   <li>Envia el resto por bloques (escenas o parrafos enteros) con contexto, glosario y guia; reintenta los errores
 *       transitorios y las respuestas invalidas con espera creciente.</li>
 *   <li>Reconstruye el documento con la estructura del original y lo guarda como PROPUESTA nueva (nunca sustituye
 *       nada: el administrador la revisa y la aprueba).</li>
 * </ol>
 * Registra tokens, coste estimado, proveedor y modelo. Un fallo deja la generacion FAILED con un mensaje sin datos
 * sensibles; lo ya aprobado o publicado no cambia.
 */
public class GenerateAdaptationUseCase {

    private static final Logger LOG = Logger.getLogger(GenerateAdaptationUseCase.class.getName());
    /** Fragmentos anteriores que acompañan a cada bloque como contexto. */
    static final int CONTEXT_UNITS = 3;

    private final ChapterAdaptationRepository adaptations;
    private final AdaptationRevisionRepository revisions;
    private final AdaptationGenerationRepository generations;
    private final ChapterRepository chapters;
    private final BookRepository books;
    private final StoryRepository stories;
    private final GlossaryRepository glossary;
    private final StyleGuideRepository styleGuides;
    private final AdaptationDocumentCodec codec;
    private final AiProvider provider;
    private final AdaptationWorker worker;
    private final AdaptationSettings settings;
    private final IdGenerator idGenerator;
    private final Clock clock;
    private final AdaptationPromptBuilder prompts;

    @SuppressWarnings("java:S107") // dependencias del caso de uso: inyectadas por constructor
    public GenerateAdaptationUseCase(ChapterAdaptationRepository adaptations, AdaptationRevisionRepository revisions,
                                     AdaptationGenerationRepository generations, ChapterRepository chapters,
                                     BookRepository books, StoryRepository stories, GlossaryRepository glossary,
                                     StyleGuideRepository styleGuides, AdaptationDocumentCodec codec,
                                     AiProvider provider, AdaptationWorker worker, AdaptationSettings settings,
                                     IdGenerator idGenerator, Clock clock) {
        this.adaptations = adaptations;
        this.revisions = revisions;
        this.generations = generations;
        this.chapters = chapters;
        this.books = books;
        this.stories = stories;
        this.glossary = glossary;
        this.styleGuides = styleGuides;
        this.codec = codec;
        this.provider = provider;
        this.worker = worker;
        this.settings = settings;
        this.idGenerator = idGenerator;
        this.clock = clock;
        this.prompts = new AdaptationPromptBuilder(codec);
    }

    /** Encola la ejecucion en el trabajador de fondo. */
    public void submit(UUID generationId) {
        worker.submit(() -> run(generationId));
    }

    /**
     * Al arrancar: lo que quedo EN CURSO lo corto un reinicio (se marca fallido; el administrador puede pedir otra) y
     * lo que quedo EN COLA se vuelve a encolar.
     */
    public void recover() {
        for (AdaptationGeneration running : generations.findByStatus(GenerationStatus.RUNNING)) {
            running.fail("interrupted by a server restart; request it again", clock.instant());
            generations.save(running);
        }
        generations.findByStatus(GenerationStatus.QUEUED).forEach(g -> submit(g.getId()));
    }

    public void run(UUID generationId) {
        Optional<AdaptationGeneration> found = generations.findById(generationId);
        if (found.isEmpty() || found.get().getStatus() != GenerationStatus.QUEUED) {
            return;
        }
        AdaptationGeneration generation = found.get();
        try {
            execute(generation);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Adaptation generation {0} failed: {1}", new Object[]{generationId, safe(e)});
            if (generation.getStatus() == GenerationStatus.QUEUED || generation.getStatus() == GenerationStatus.RUNNING) {
                generation.fail(safe(e), clock.instant());
                generations.save(generation);
            }
        }
    }

    private void execute(AdaptationGeneration generation) {
        ChapterAdaptation adaptation = adaptations.findById(generation.getAdaptationId())
                .orElseThrow(() -> new IllegalStateException("adaptation not found"));
        Chapter chapter = chapters.findById(adaptation.getChapterId())
                .orElseThrow(() -> new IllegalStateException("the original chapter no longer exists"));
        SourceSnapshot source = new SourceSnapshot(chapter.getVersion(), chapter.getTitle(), chapter.getContent());
        SegmentedDocument document = codec.segment(source.content());

        // Lo ya adaptado de los fragmentos cuyo original no cambio (misma huella), y el titulo si no cambio.
        AdaptationRevision base = generation.getBaseRevisionId() == null ? null
                : revisions.findById(generation.getBaseRevisionId()).orElse(null);
        boolean reuse = generation.isReuseUnchanged() && base != null;
        Map<String, String> adapted = reuse ? reusedUnits(base, document) : new LinkedHashMap<>();
        int reused = adapted.size();
        // Lo que no tiene letras (separadores, puntos suspensivos, numeros) se conserva tal cual, sin la IA.
        for (AdaptationUnit unit : document.units()) {
            if (!adapted.containsKey(unit.id()) && !hasLetters(codec.plainText(unit.markup()))) {
                adapted.put(unit.id(), unit.markup());
            }
        }
        String title = reuse && base.getSourceTitle().equals(source.title()) ? base.getTitle() : null;
        List<AdaptationUnit> pending = document.units().stream().filter(u -> !adapted.containsKey(u.id())).toList();

        generation.start(source.version(), chapter.getWordCount(), document.units().size(), reused,
                clock.instant());
        if (!generations.claim(generation)) {
            return; // otro trabajador la tomo
        }

        Context context = context(chapter, adaptation.getTargetLocale());
        List<List<AdaptationUnit>> chunks = AdaptationChunker.chunk(pending, settings.chunkCharacters());
        if (chunks.isEmpty() && title == null) {
            chunks = List.of(List.of()); // solo cambio el titulo
        }
        for (List<AdaptationUnit> chunk : chunks) {
            String adaptedTitle = adaptChunk(generation, context, source, document, chunk, adapted, title == null);
            if (title == null) {
                title = adaptedTitle;
            }
            generation.progress(adapted.size());
            generations.save(generation);
        }

        RebuiltDocument rebuilt = codec.rebuild(source.content(), adapted);
        AdaptationRevision revision = revisions.insert(AdaptationRevision.propose(idGenerator.newId(),
                adaptation.getId(), source, truncate(title, AdaptationRevision.MAX_TITLE), rebuilt.json(),
                rebuilt.wordCount(), RevisionOrigin.AI, generation.getId(),
                base == null ? null : base.getId(), clock.instant()));
        generation.succeed(revision.getId(), clock.instant());
        generations.save(generation);
        LOG.log(Level.INFO, "Adaptation generation {0} done: model={1}, words={2}, reused={3}/{4} units, "
                        + "tokens in={5} out={6}, estimated cost USD {7}",
                new Object[]{generation.getId(), generation.getModel(), generation.getSourceWords(),
                        generation.getSegmentsReused(), generation.getSegmentsTotal(), generation.getInputTokens(),
                        generation.getOutputTokens(), generation.getEstimatedCost().toPlainString()});
    }

    /**
     * Adapta un bloque (y el titulo, si se pide) con reintentos ante errores transitorios del proveedor y respuestas
     * que no cumplen el formato. Los fragmentos validos de una respuesta se aceptan (en {@code adapted}) y solo se
     * vuelven a pedir los que faltaron o no se aceptaron: un fragmento que la IA omite no tira el bloque entero. Cada
     * llamada que no completa el bloque cuenta como un intento.
     *
     * @return el titulo adaptado si se pidio; null si no
     */
    @SuppressWarnings("java:S107") // todo lo que hace falta para rehacer el lote con los que faltan
    private String adaptChunk(AdaptationGeneration generation, Context context, SourceSnapshot source,
                              SegmentedDocument document, List<AdaptationUnit> chunk, Map<String, String> adapted,
                              boolean withTitle) {
        String title = null;
        boolean titlePending = withTitle;
        List<AdaptationUnit> remaining = chunk;
        RuntimeException last = null;
        boolean wait = false;
        for (int attempt = 0; attempt < settings.maxAttempts(); attempt++) {
            if (wait) {
                pause(settings.retryBackoff().multipliedBy(1L << (attempt - 1)));
            }
            AdaptationBatch batch = new AdaptationBatch(context.storyTitle(), context.bookTitle(),
                    titlePending ? source.title() : null, remaining, preceding(document, remaining, adapted, false),
                    preceding(document, remaining, adapted, true), context.previousChapterEnding());
            AiPrompt prompt = prompts.build(context.locale(), batch, context.guide(), context.glossary(),
                    settings.maxOutputTokens());
            AiCompletion completion;
            try {
                completion = provider.complete(prompt);
            } catch (AiProviderException e) {
                generation.recordFailedCall();
                last = e;
                if (!e.isRetryable()) {
                    throw e;
                }
                wait = true;
                continue;
            }
            generation.recordCall(completion.model(), completion.inputTokens(), completion.outputTokens(),
                    settings.cost(completion.inputTokens(), completion.outputTokens()));
            AdaptationReply reply;
            try {
                reply = codec.decodeReply(completion.text(), batch);
            } catch (InvalidMarkupException e) {
                last = e;
                wait = true;
                continue;
            }
            adapted.putAll(reply.units());
            if (titlePending) {
                title = adaptedTitle(reply, source);
                titlePending = false;
            }
            if (reply.complete()) {
                return title;
            }
            last = new InvalidMarkupException(reply.problems().values().iterator().next());
            remaining = remaining.stream().filter(u -> !adapted.containsKey(u.id())).toList();
            // Si algo avanzo, se pide el resto enseguida; si nada valio, se espera como ante un error.
            wait = reply.units().isEmpty();
        }
        throw last == null ? new IllegalStateException("no attempts") : last;
    }

    static boolean hasLetters(String text) {
        return text.codePoints().anyMatch(Character::isLetter);
    }

    private record Context(String locale, String storyTitle, String bookTitle, List<String> previousChapterEnding,
                           StyleGuide guide, List<GlossaryTerm> glossary) {
    }

    private Context context(Chapter chapter, String locale) {
        Book book = books.findById(chapter.getBookId()).orElse(null);
        Story story = book == null ? null : stories.findById(book.getStoryId()).orElse(null);
        StyleGuide guide = styleGuides.find(locale).orElse(null);
        List<GlossaryTerm> terms = glossary.findByTargetLocale(locale);
        return new Context(locale, story == null ? "" : story.getTitle(), book == null ? "" : book.getTitle(),
                previousChapterEnding(chapter, locale), guide, terms);
    }

    /** Ultimos fragmentos de la adaptacion vigente del capitulo anterior del mismo libro (continuidad). */
    private List<String> previousChapterEnding(Chapter chapter, String locale) {
        ChapterSummary previous = null;
        for (ChapterSummary c : chapters.findSummariesByBook(chapter.getBookId())) {
            if (c.position() < chapter.getPosition() && (previous == null || c.position() > previous.position())) {
                previous = c;
            }
        }
        if (previous == null) {
            return List.of();
        }
        return adaptations.findByChapterAndLocale(previous.id(), locale)
                .map(ChapterAdaptation::getCurrentRevisionId)
                .flatMap(revisions::findById)
                .map(r -> {
                    List<AdaptationUnit> units = codec.segment(r.getContent()).units();
                    return units.subList(Math.max(0, units.size() - CONTEXT_UNITS), units.size()).stream()
                            .map(u -> codec.plainText(u.markup())).toList();
                })
                .orElse(List.of());
    }

    /** Hasta {@link #CONTEXT_UNITS} fragmentos antes del bloque: originales o, si ya estan, adaptados. */
    private List<String> preceding(SegmentedDocument document, List<AdaptationUnit> chunk,
                                   Map<String, String> adapted, boolean adaptedSide) {
        if (chunk.isEmpty()) {
            return List.of();
        }
        int first = document.units().indexOf(chunk.getFirst());
        List<String> lines = new ArrayList<>();
        for (int i = Math.max(0, first - CONTEXT_UNITS); i < first; i++) {
            AdaptationUnit unit = document.units().get(i);
            String markup = adaptedSide ? adapted.get(unit.id()) : unit.markup();
            if (markup != null) {
                lines.add(codec.plainText(markup));
            }
        }
        return lines;
    }

    private static String adaptedTitle(AdaptationReply reply, SourceSnapshot source) {
        return reply.title() == null || reply.title().isBlank() ? source.title() : reply.title().strip();
    }

    /** Lo adaptado en la version base de los fragmentos cuyo original no cambio (misma huella). */
    private Map<String, String> reusedUnits(AdaptationRevision base, SegmentedDocument document) {
        Map<String, String> previous = reusable(base);
        Map<String, String> adapted = new LinkedHashMap<>();
        for (AdaptationUnit unit : document.units()) {
            String reused = previous.get(fingerprint(unit));
            if (reused != null) {
                adapted.put(unit.id(), reused);
            }
        }
        return adapted;
    }

    /**
     * Huella del original de cada fragmento -> su version adaptada en la version base, solo si la adaptacion conserva
     * la estructura de su original (si el administrador añadio o quito parrafos, no se puede emparejar: se adapta entero).
     */
    private Map<String, String> reusable(AdaptationRevision base) {
        SegmentedDocument oldSource = codec.segment(base.getSourceContent());
        SegmentedDocument oldAdapted = codec.segment(base.getContent());
        if (!oldSource.signature().equals(oldAdapted.signature())) {
            return Map.of();
        }
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < oldSource.units().size(); i++) {
            map.putIfAbsent(fingerprint(oldSource.units().get(i)), oldAdapted.units().get(i).markup());
        }
        return map;
    }

    static String fingerprint(AdaptationUnit unit) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((unit.kind() + "\u0000" + unit.markup()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void pause(Duration wait) {
        if (wait.isZero()) {
            return;
        }
        try {
            Thread.sleep(wait);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted");
        }
    }

    private static String truncate(String text, int max) {
        String value = text == null || text.isBlank() ? "Untitled" : text.strip();
        return value.length() > max ? value.substring(0, max).strip() : value;
    }

    /** Mensaje de error para guardar y mostrar: sin trazas ni datos de la peticion. */
    static String safe(RuntimeException e) {
        if (e instanceof InvalidMarkupException) {
            return "the AI answer did not keep the document structure: " + e.getMessage();
        }
        if (e instanceof CustomException || e instanceof IllegalStateException) {
            return e.getMessage();
        }
        return "unexpected error (" + e.getClass().getSimpleName() + ")";
    }
}

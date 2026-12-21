package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.AdaptationSettings;
import co.com.canalavuuna.model.adaptation.AiCompletion;
import co.com.canalavuuna.model.adaptation.AiPrompt;
import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.GlossaryTerm;
import co.com.canalavuuna.model.adaptation.MetadataAdaptation;
import co.com.canalavuuna.model.adaptation.MetadataGeneration;
import co.com.canalavuuna.model.adaptation.MetadataKind;
import co.com.canalavuuna.model.adaptation.MetadataText;
import co.com.canalavuuna.model.adaptation.RevisionOrigin;
import co.com.canalavuuna.model.adaptation.StyleGuide;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.exceptions.AiProviderException;
import co.com.canalavuuna.model.adaptation.exceptions.InvalidMarkupException;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationDocumentCodec;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationGenerationRepository;
import co.com.canalavuuna.model.adaptation.gateways.AiProvider;
import co.com.canalavuuna.model.adaptation.gateways.GlossaryRepository;
import co.com.canalavuuna.model.adaptation.gateways.MetadataAdaptationRepository;
import co.com.canalavuuna.model.adaptation.gateways.MetadataGenerationRepository;
import co.com.canalavuuna.model.adaptation.gateways.StyleGuideRepository;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.BookOrder;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.exceptions.BookNotFoundException;
import co.com.canalavuuna.model.story.exceptions.StoryNotFoundException;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Titulos y descripciones de relatos y libros en otros idiomas, desde el panel. La IA solo genera una propuesta (y
 * registra modelo, tokens y coste); el administrador la revisa, la corrige si quiere y la publica. El español es el
 * original y nada de esto lo modifica. Las generaciones son una sola llamada corta: se hacen en la peticion, sin cola,
 * y cuentan para el mismo limite diario que las de los capitulos.
 */
public class ManageMetadataAdaptationsUseCase {

    /** Cambiar las instrucciones de forma que cambie el resultado = subir la version (queda en cada generacion). */
    public static final String PROMPT_VERSION = "meta-v1";

    static final int MAX_TITLE = 150;
    static final int MAX_DESCRIPTION = 1000;
    private static final Duration DAY = Duration.ofHours(24);
    private static final String TITLE = "title";
    private static final String DESCRIPTION = "description";

    private static final List<String> RULES = List.of(
            "Act as a literary translator, never as a co-author: translate, do not rewrite.",
            "Keep the meaning, tone and intent of the original; do not add or remove information.",
            "A title must stay a short, natural title in the target language (use its usual capitalization).",
            "Do not rename or translate proper names unless the glossary says so.",
            "Follow the glossary strictly.");

    /** Lo que muestra el panel por cada relato o libro. */
    public record Item(MetadataKind kind, UUID entityId, BookKind bookKind, MetadataText source,
                       MetadataAdaptation adaptation, List<MetadataGeneration> generations) {
    }

    private record Source(MetadataText text, String storyTitle) {
    }

    private final StoryRepository stories;
    private final BookRepository books;
    private final MetadataAdaptationRepository adaptations;
    private final MetadataGenerationRepository metadataGenerations;
    private final AdaptationGenerationRepository generations;
    private final GlossaryRepository glossary;
    private final StyleGuideRepository styleGuides;
    private final AdaptationDocumentCodec codec;
    private final AiProvider provider;
    private final AdaptationSettings settings;
    private final IdGenerator idGenerator;
    private final Clock clock;

    @SuppressWarnings("java:S107") // dependencias del caso de uso: inyectadas por constructor
    public ManageMetadataAdaptationsUseCase(StoryRepository stories, BookRepository books,
                                            MetadataAdaptationRepository adaptations,
                                            MetadataGenerationRepository metadataGenerations,
                                            AdaptationGenerationRepository generations, GlossaryRepository glossary,
                                            StyleGuideRepository styleGuides, AdaptationDocumentCodec codec,
                                            AiProvider provider, AdaptationSettings settings,
                                            IdGenerator idGenerator, Clock clock) {
        this.stories = stories;
        this.books = books;
        this.adaptations = adaptations;
        this.metadataGenerations = metadataGenerations;
        this.generations = generations;
        this.glossary = glossary;
        this.styleGuides = styleGuides;
        this.codec = codec;
        this.provider = provider;
        this.settings = settings;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    /** El relato y sus libros (en orden de lectura) con su original, su traduccion y lo que costo generarla. */
    public List<Item> overview(UUID storyId, String targetLocale) {
        String locale = AdaptationLocale.target(targetLocale);
        Story story = stories.findById(storyId).orElseThrow(StoryNotFoundException::new);
        List<Book> storyBooks = books.findByStory(storyId).stream().sorted(BookOrder.READING).toList();

        Map<UUID, MetadataAdaptation> storyAdaptations = byEntity(MetadataKind.STORY, List.of(storyId), locale);
        Map<UUID, MetadataAdaptation> bookAdaptations = byEntity(MetadataKind.BOOK,
                storyBooks.stream().map(Book::getId).toList(), locale);
        List<UUID> adaptationIds = new ArrayList<>();
        storyAdaptations.values().forEach(a -> adaptationIds.add(a.getId()));
        bookAdaptations.values().forEach(a -> adaptationIds.add(a.getId()));
        Map<UUID, List<MetadataGeneration>> attempts = adaptationIds.isEmpty() ? Map.of()
                : metadataGenerations.findByAdaptations(adaptationIds).stream()
                .collect(Collectors.groupingBy(MetadataGeneration::metadataAdaptationId));

        List<Item> items = new ArrayList<>();
        items.add(item(MetadataKind.STORY, story.getId(), null,
                new MetadataText(story.getTitle(), story.getDescription()), storyAdaptations, attempts));
        for (Book book : storyBooks) {
            items.add(item(MetadataKind.BOOK, book.getId(), book.getKind(),
                    new MetadataText(book.getTitle(), book.getDescription()), bookAdaptations, attempts));
        }
        return items;
    }

    private static Item item(MetadataKind kind, UUID entityId, BookKind bookKind, MetadataText source,
                             Map<UUID, MetadataAdaptation> adaptations,
                             Map<UUID, List<MetadataGeneration>> attempts) {
        MetadataAdaptation adaptation = adaptations.get(entityId);
        return new Item(kind, entityId, bookKind, source, adaptation,
                adaptation == null ? List.of() : attempts.getOrDefault(adaptation.getId(), List.of()));
    }

    private Map<UUID, MetadataAdaptation> byEntity(MetadataKind kind, List<UUID> ids, String locale) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return adaptations.findByEntities(kind, ids, locale).stream()
                .collect(Collectors.toMap(MetadataAdaptation::getEntityId, Function.identity()));
    }

    /**
     * Pide a la IA el titulo y la descripcion traducidos y los deja como propuesta (reemplaza la propuesta sin publicar
     * que hubiera). Registra la generacion (modelo, tokens, coste) tambien si falla.
     */
    public MetadataAdaptation generate(MetadataKind kind, UUID entityId, String targetLocale) {
        String locale = AdaptationLocale.target(targetLocale);
        if (!provider.isConfigured()) {
            throw AdaptationException.notConfigured();
        }
        Source source = source(kind, entityId);
        if (generations.countCreatedSince(clock.instant().minus(DAY)) >= settings.maxGenerationsPerDay()) {
            throw AdaptationException.limitReached();
        }
        MetadataAdaptation adaptation = ensure(kind, entityId, locale);
        Usage usage = new Usage();
        MetadataText translated;
        try {
            translated = call(prompt(kind, locale, source), source.text(), usage);
        } catch (RuntimeException e) {
            log(adaptation, usage, GenerationStatus.FAILED, GenerateAdaptationUseCase.safe(e));
            throw e instanceof InvalidMarkupException
                    ? new AiProviderException("invalid answer: " + e.getMessage(), false) : e;
        }
        log(adaptation, usage, GenerationStatus.SUCCEEDED, null);
        // Sobre la version actual (pudo cambiar durante la llamada): la propuesta de la IA es lo ultimo que se pidio.
        MetadataAdaptation current = adaptations.find(kind, entityId, locale).orElse(adaptation);
        int expected = current.getLockVersion();
        current.propose(source.text(), translated, RevisionOrigin.AI, clock.instant());
        if (!adaptations.save(current, expected)) {
            throw AdaptationException.conflict();
        }
        return current;
    }

    /** Propuesta escrita o corregida a mano (no se publica hasta {@link #publish}). */
    public MetadataAdaptation saveProposal(MetadataKind kind, UUID entityId, String targetLocale, String title,
                                           String description, int expectedLock) {
        String locale = AdaptationLocale.target(targetLocale);
        Source source = source(kind, entityId);
        MetadataText text = validated(new MetadataText(title, description), source.text());
        MetadataAdaptation adaptation = ensure(kind, entityId, locale);
        return update(adaptation, expectedLock, a -> a.propose(source.text(), text, RevisionOrigin.MANUAL,
                clock.instant()));
    }

    /** Publica la propuesta: es lo que veran los lectores al elegir ese idioma. */
    public MetadataAdaptation publish(MetadataKind kind, UUID entityId, String targetLocale, int expectedLock) {
        MetadataAdaptation adaptation = existing(kind, entityId, targetLocale);
        if (!adaptation.hasProposal()) {
            throw AdaptationException.wrongState("there is no proposal to publish");
        }
        return update(adaptation, expectedLock, a -> a.publishProposal(clock.instant()));
    }

    public MetadataAdaptation discard(MetadataKind kind, UUID entityId, String targetLocale, int expectedLock) {
        MetadataAdaptation adaptation = existing(kind, entityId, targetLocale);
        if (!adaptation.hasProposal()) {
            throw AdaptationException.wrongState("there is no proposal to discard");
        }
        return update(adaptation, expectedLock, a -> a.discardProposal(clock.instant()));
    }

    /** Retira la traduccion publicada: los lectores vuelven a ver el original español. */
    public MetadataAdaptation unpublish(MetadataKind kind, UUID entityId, String targetLocale, int expectedLock) {
        MetadataAdaptation adaptation = existing(kind, entityId, targetLocale);
        if (!adaptation.isPublished()) {
            throw AdaptationException.wrongState("it is not published");
        }
        return update(adaptation, expectedLock, a -> a.unpublish(clock.instant()));
    }

    private MetadataAdaptation update(MetadataAdaptation adaptation, int expectedLock,
                                      java.util.function.Consumer<MetadataAdaptation> change) {
        if (adaptation.getLockVersion() != expectedLock) {
            throw AdaptationException.conflict();
        }
        change.accept(adaptation);
        if (!adaptations.save(adaptation, expectedLock)) {
            throw AdaptationException.conflict();
        }
        return adaptation;
    }

    private MetadataAdaptation existing(MetadataKind kind, UUID entityId, String targetLocale) {
        String locale = AdaptationLocale.target(targetLocale);
        source(kind, entityId);
        return adaptations.find(kind, entityId, locale).orElseThrow(AdaptationException::notFound);
    }

    private MetadataAdaptation ensure(MetadataKind kind, UUID entityId, String locale) {
        return adaptations.find(kind, entityId, locale).orElseGet(() -> adaptations.createIfAbsent(
                MetadataAdaptation.create(idGenerator.newId(), kind, entityId, locale, clock.instant())));
    }

    private Source source(MetadataKind kind, UUID entityId) {
        if (kind == MetadataKind.STORY) {
            Story story = stories.findById(entityId).orElseThrow(StoryNotFoundException::new);
            return new Source(new MetadataText(story.getTitle(), story.getDescription()), null);
        }
        Book book = books.findById(entityId).orElseThrow(BookNotFoundException::new);
        String storyTitle = stories.findById(book.getStoryId()).map(Story::getTitle).orElse(null);
        return new Source(new MetadataText(book.getTitle(), book.getDescription()), storyTitle);
    }

    /** Titulo obligatorio; descripcion solo si el original la tiene. */
    private static MetadataText validated(MetadataText text, MetadataText source) {
        if (text.title().isEmpty() || text.title().length() > MAX_TITLE) {
            throw AdaptationException.invalid("the title is required and has at most " + MAX_TITLE + " characters");
        }
        if (text.description() != null && text.description().length() > MAX_DESCRIPTION) {
            throw AdaptationException.invalid("the description has at most " + MAX_DESCRIPTION + " characters");
        }
        return source.description() == null ? new MetadataText(text.title(), null) : text;
    }

    // -----------------------------------------------------------------------------------------------------------
    // Llamada a la IA
    // -----------------------------------------------------------------------------------------------------------

    /** Consumo acumulado de los intentos de una generacion. */
    private static final class Usage {
        private int attempts;
        private int inputTokens;
        private int outputTokens;
        private BigDecimal cost = BigDecimal.ZERO;
        private String model;
    }

    private AiPrompt prompt(MetadataKind kind, String locale, Source source) {
        String language = AdaptationLocale.englishName(locale);
        String what = kind == MetadataKind.STORY ? "story (a saga)" : "book of a story";
        StringBuilder system = new StringBuilder()
                .append("You translate the title and the description of a ").append(what)
                .append(" of a fantasy saga set in the World of Warcraft universe from ")
                .append(AdaptationLocale.englishName(AdaptationLocale.SOURCE))
                .append(" (the original, always authoritative) into ").append(language).append(".\n\nRules:\n");
        RULES.forEach(rule -> system.append("- ").append(rule).append('\n'));
        StyleGuide guide = styleGuides.find(locale).orElse(null);
        Map<String, String> sections = guide == null ? Map.of() : guide.sections();
        if (!sections.isEmpty()) {
            system.append("\nEditorial style guide:\n");
            sections.forEach((name, text) -> system.append("- ").append(name).append(": ").append(text).append('\n'));
        }
        List<GlossaryTerm> terms = relevantTerms(source, glossary.findByTargetLocale(locale));
        if (!terms.isEmpty()) {
            system.append("\nGlossary (source term => required ").append(language).append(" term):\n");
            terms.forEach(term -> system.append("- ").append(term.sourceTerm()).append(" => ")
                    .append(term.targetTerm()).append(term.notes() == null ? "" : ". Note: " + term.notes())
                    .append('\n'));
        }
        system.append("""

                Input: a JSON object with "title", an optional "description" and, for a book, the "story" title \
                (context only, do not translate it).
                Output: only a JSON object {"title": string, "description": string or null} (description null if \
                no description was given).""");
        Map<String, String> input = new LinkedHashMap<>();
        if (source.storyTitle() != null) {
            input.put("story", source.storyTitle());
        }
        input.put(TITLE, source.text().title());
        if (source.text().description() != null) {
            input.put(DESCRIPTION, source.text().description());
        }
        return new AiPrompt(system.toString(), codec.encodeFields(input), Math.min(2_000, settings.maxOutputTokens()));
    }

    private static List<GlossaryTerm> relevantTerms(Source source, List<GlossaryTerm> terms) {
        String haystack = AdaptationPromptBuilder.fold(source.text().title() + "\n"
                + (source.text().description() == null ? "" : source.text().description()));
        return terms.stream().filter(GlossaryTerm::active)
                .filter(term -> haystack.contains(AdaptationPromptBuilder.fold(term.sourceTerm()))).toList();
    }

    /** Una llamada con reintentos ante errores transitorios o respuestas que no cumplen el formato. */
    private MetadataText call(AiPrompt prompt, MetadataText source, Usage usage) {
        RuntimeException last = null;
        for (int attempt = 0; attempt < settings.maxAttempts(); attempt++) {
            if (attempt > 0) {
                pause(settings.retryBackoff().multipliedBy(1L << (attempt - 1)));
            }
            usage.attempts++;
            AiCompletion completion;
            try {
                completion = provider.complete(prompt);
            } catch (AiProviderException e) {
                last = e;
                if (!e.isRetryable()) {
                    throw e;
                }
                continue;
            }
            usage.model = completion.model();
            usage.inputTokens += Math.max(0, completion.inputTokens());
            usage.outputTokens += Math.max(0, completion.outputTokens());
            usage.cost = usage.cost.add(settings.cost(completion.inputTokens(), completion.outputTokens()));
            try {
                return decode(completion.text(), source);
            } catch (InvalidMarkupException e) {
                last = e;
            }
        }
        throw last == null ? new IllegalStateException("no attempts") : last;
    }

    private MetadataText decode(String text, MetadataText source) {
        Map<String, String> fields = codec.decodeFields(text);
        String title = fields.getOrDefault(TITLE, "").strip();
        if (title.isEmpty() || title.length() > MAX_TITLE) {
            throw new InvalidMarkupException("the answer has no valid title");
        }
        if (source.description() == null) {
            return new MetadataText(title, null);
        }
        String description = fields.getOrDefault(DESCRIPTION, "").strip();
        if (description.isEmpty() || description.length() > MAX_DESCRIPTION) {
            throw new InvalidMarkupException("the answer has no valid description");
        }
        return new MetadataText(title, description);
    }

    private void log(MetadataAdaptation adaptation, Usage usage, GenerationStatus status, String error) {
        Instant now = clock.instant();
        metadataGenerations.insert(new MetadataGeneration(idGenerator.newId(), adaptation.getId(), provider.name(),
                usage.model == null || usage.model.isBlank() ? provider.model() : usage.model, PROMPT_VERSION, status,
                usage.attempts, usage.inputTokens, usage.outputTokens, usage.cost, error, now));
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
}

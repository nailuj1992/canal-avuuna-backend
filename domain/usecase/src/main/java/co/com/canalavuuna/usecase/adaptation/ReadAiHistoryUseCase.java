package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.AiHistory;
import co.com.canalavuuna.model.adaptation.AiHistoryEntry;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;
import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.MetadataAdaptation;
import co.com.canalavuuna.model.adaptation.MetadataGeneration;
import co.com.canalavuuna.model.adaptation.MetadataKind;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationGenerationRepository;
import co.com.canalavuuna.model.adaptation.gateways.ChapterAdaptationRepository;
import co.com.canalavuuna.model.adaptation.gateways.MetadataAdaptationRepository;
import co.com.canalavuuna.model.adaptation.gateways.MetadataGenerationRepository;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Historial de todas las generaciones con IA (capitulos y titulos de relatos y libros) de un periodo: modelo,
 * intentos, tokens, coste y errores. Solo lectura. Cada generacion de capitulo puede haber hecho varias llamadas (una
 * por bloque y los reintentos): se muestran sumadas, que es como se registran.
 */
public class ReadAiHistoryUseCase {

    /** Periodo por defecto y maximo. */
    static final Duration DEFAULT_PERIOD = Duration.ofDays(30);
    static final Duration MAX_PERIOD = Duration.ofDays(366);
    /** Filas devueltas como mucho (los totales cuentan todas). */
    static final int MAX_ENTRIES = 1_000;

    private static final String CHAPTER = "CHAPTER";

    private final AdaptationGenerationRepository generations;
    private final MetadataGenerationRepository metadataGenerations;
    private final ChapterAdaptationRepository adaptations;
    private final MetadataAdaptationRepository metadata;
    private final StoryRepository stories;
    private final BookRepository books;
    private final ChapterRepository chapters;
    private final Clock clock;

    @SuppressWarnings("java:S107") // dependencias del caso de uso: inyectadas por constructor
    public ReadAiHistoryUseCase(AdaptationGenerationRepository generations,
                                MetadataGenerationRepository metadataGenerations,
                                ChapterAdaptationRepository adaptations, MetadataAdaptationRepository metadata,
                                StoryRepository stories, BookRepository books, ChapterRepository chapters,
                                Clock clock) {
        this.generations = generations;
        this.metadataGenerations = metadataGenerations;
        this.adaptations = adaptations;
        this.metadata = metadata;
        this.stories = stories;
        this.books = books;
        this.chapters = chapters;
        this.clock = clock;
    }

    /**
     * @param from   desde (incluido); por defecto, 30 dias antes de {@code to}
     * @param to     hasta (excluido); por defecto, ahora
     * @param status solo ese estado (null = todos)
     * @param model  solo ese modelo (null o vacio = todos)
     */
    public AiHistory history(Instant from, Instant to, GenerationStatus status, String model) {
        Instant end = to == null ? clock.instant() : to;
        Instant start = from == null ? end.minus(DEFAULT_PERIOD) : from;
        if (!start.isBefore(end) || Duration.between(start, end).compareTo(MAX_PERIOD) > 0) {
            throw AdaptationException.invalid("the period must be positive and of at most 366 days");
        }
        Names names = new Names();
        List<AiHistoryEntry> all = new ArrayList<>();
        all.addAll(chapterEntries(generations.findCreatedBetween(start, end), names));
        all.addAll(titleEntries(metadataGenerations.findCreatedBetween(start, end), names));
        String modelFilter = model == null || model.isBlank() ? null : model.strip();
        List<AiHistoryEntry> filtered = all.stream()
                .filter(e -> status == null || e.status() == status)
                .filter(e -> modelFilter == null || modelFilter.equals(e.model()))
                .sorted(Comparator.comparing(AiHistoryEntry::createdAt).reversed())
                .toList();

        long input = 0;
        long output = 0;
        BigDecimal cost = BigDecimal.ZERO;
        int succeeded = 0;
        int failed = 0;
        for (AiHistoryEntry e : filtered) {
            input += e.inputTokens();
            output += e.outputTokens();
            cost = cost.add(e.estimatedCost());
            succeeded += e.status() == GenerationStatus.SUCCEEDED ? 1 : 0;
            failed += e.status() == GenerationStatus.FAILED ? 1 : 0;
        }
        // Los modelos de todo el periodo (para el filtro), no solo de lo filtrado.
        List<String> models = new ArrayList<>(all.stream().map(AiHistoryEntry::model).filter(Objects::nonNull)
                .collect(Collectors.toCollection(TreeSet::new)));
        return new AiHistory(start, end, filtered.stream().limit(MAX_ENTRIES).toList(),
                filtered.size() > MAX_ENTRIES, filtered.size(), succeeded, failed, input, output, cost, models);
    }

    private List<AiHistoryEntry> chapterEntries(List<AdaptationGeneration> found, Names names) {
        if (found.isEmpty()) {
            return List.of();
        }
        Map<UUID, ChapterAdaptation> byId = adaptations.findByIds(found.stream()
                        .map(AdaptationGeneration::getAdaptationId).distinct().toList()).stream()
                .collect(Collectors.toMap(ChapterAdaptation::getId, Function.identity()));
        return found.stream().map(g -> {
            ChapterAdaptation a = byId.get(g.getAdaptationId());
            ChapterSummary chapter = a == null ? null : names.chapters().get(a.getChapterId());
            Book book = chapter == null ? null : names.books().get(chapter.bookId());
            Story story = book == null ? null : names.stories().get(book.getStoryId());
            return new AiHistoryEntry(g.getId(), g.getCreatedAt(), CHAPTER, a == null ? null : a.getChapterId(),
                    story == null ? null : story.getId(), story == null ? null : story.getTitle(),
                    chapter == null ? null : chapter.title(), a == null ? null : a.getTargetLocale(), g.getStatus(),
                    g.getProvider(), g.getModel(), g.getPromptVersion(), g.getAttempts(), g.getSegmentsTotal(),
                    g.getSourceWords(), g.getInputTokens(), g.getOutputTokens(), g.getEstimatedCost(),
                    g.getErrorMessage());
        }).toList();
    }

    private List<AiHistoryEntry> titleEntries(List<MetadataGeneration> found, Names names) {
        if (found.isEmpty()) {
            return List.of();
        }
        Map<UUID, MetadataAdaptation> byId = metadata.findByIds(found.stream()
                        .map(MetadataGeneration::metadataAdaptationId).distinct().toList()).stream()
                .collect(Collectors.toMap(MetadataAdaptation::getId, Function.identity()));
        return found.stream().map(g -> {
            MetadataAdaptation m = byId.get(g.metadataAdaptationId());
            Story story = null;
            String title = null;
            if (m != null && m.getKind() == MetadataKind.STORY) {
                story = names.stories().get(m.getEntityId());
                title = story == null ? null : story.getTitle();
            } else if (m != null) {
                Book book = names.books().get(m.getEntityId());
                story = book == null ? null : names.stories().get(book.getStoryId());
                title = book == null ? null : book.getTitle();
            }
            return new AiHistoryEntry(g.id(), g.createdAt(), m == null ? MetadataKind.STORY.name() : m.getKind().name(),
                    m == null ? null : m.getEntityId(), story == null ? null : story.getId(),
                    story == null ? null : story.getTitle(), title, m == null ? null : m.getTargetLocale(),
                    g.status(), g.provider(), g.model(), g.promptVersion(), g.attempts(), 1, 0, g.inputTokens(),
                    g.outputTokens(), g.estimatedCost(), g.errorMessage());
        }).toList();
    }

    /** Relatos, libros y capitulos actuales por id, cargados solo si hacen falta. */
    private final class Names {
        private Map<UUID, Story> storyMap;
        private Map<UUID, Book> bookMap;
        private Map<UUID, ChapterSummary> chapterMap;

        Map<UUID, Story> stories() {
            if (storyMap == null) {
                storyMap = ReadAiHistoryUseCase.this.stories.findAllOrdered().stream()
                        .collect(Collectors.toMap(Story::getId, Function.identity()));
            }
            return storyMap;
        }

        Map<UUID, Book> books() {
            if (bookMap == null) {
                bookMap = ReadAiHistoryUseCase.this.books.findAll().stream()
                        .collect(Collectors.toMap(Book::getId, Function.identity()));
            }
            return bookMap;
        }

        Map<UUID, ChapterSummary> chapters() {
            if (chapterMap == null) {
                chapterMap = ReadAiHistoryUseCase.this.chapters.findAllSummaries().stream()
                        .collect(Collectors.toMap(ChapterSummary::id, Function.identity()));
            }
            return chapterMap;
        }
    }
}

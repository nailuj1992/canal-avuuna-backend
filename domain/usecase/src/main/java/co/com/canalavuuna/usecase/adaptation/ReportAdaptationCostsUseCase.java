package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationCostReport;
import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.AdaptationSettings;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;
import co.com.canalavuuna.model.adaptation.ChapterCost;
import co.com.canalavuuna.model.adaptation.GenerationStatus;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationGenerationRepository;
import co.com.canalavuuna.model.adaptation.gateways.ChapterAdaptationRepository;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookOrder;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.exceptions.StoryNotFoundException;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Informe de costes de las adaptaciones de un relato: modelo, tokens y coste estimado por capitulo, y cuanto costaria
 * adaptar lo que falta con el coste medio por palabra observado. Sirve para presupuestar la obra antes de traducirla
 * entera (adaptar unos capitulos de muestra y mirar la proyeccion).
 */
public class ReportAdaptationCostsUseCase {

    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);

    private final StoryRepository stories;
    private final BookRepository books;
    private final ChapterRepository chapters;
    private final ChapterAdaptationRepository adaptations;
    private final AdaptationGenerationRepository generations;
    private final AdaptationSettings settings;

    public ReportAdaptationCostsUseCase(StoryRepository stories, BookRepository books, ChapterRepository chapters,
                                        ChapterAdaptationRepository adaptations,
                                        AdaptationGenerationRepository generations, AdaptationSettings settings) {
        this.stories = stories;
        this.books = books;
        this.chapters = chapters;
        this.adaptations = adaptations;
        this.generations = generations;
        this.settings = settings;
    }

    public AdaptationCostReport report(UUID storyId, String targetLocale) {
        String locale = AdaptationLocale.target(targetLocale);
        stories.findById(storyId).orElseThrow(StoryNotFoundException::new);
        List<Book> storyBooks = books.findByStory(storyId).stream().sorted(BookOrder.READING).toList();
        List<ChapterSummary> storyChapters = new ArrayList<>();
        Map<UUID, String> bookTitles = storyBooks.stream().collect(Collectors.toMap(Book::getId, Book::getTitle));
        storyBooks.forEach(b -> storyChapters.addAll(chapters.findSummariesByBook(b.getId())));

        Map<UUID, ChapterAdaptation> byChapter = adaptations
                .findByChapters(storyChapters.stream().map(ChapterSummary::id).toList(), locale).stream()
                .collect(Collectors.toMap(ChapterAdaptation::getChapterId, Function.identity()));
        Map<UUID, List<AdaptationGeneration>> byAdaptation = generations
                .findByAdaptations(byChapter.values().stream().map(ChapterAdaptation::getId).toList()).stream()
                .collect(Collectors.groupingBy(AdaptationGeneration::getAdaptationId));

        List<ChapterCost> rows = new ArrayList<>();
        TreeSet<String> models = new TreeSet<>();
        long totalWords = 0;
        long pendingWords = 0;
        long input = 0;
        long output = 0;
        int count = 0;
        BigDecimal total = BigDecimal.ZERO;
        // Base de la proyeccion: generaciones completas (sin reutilizar parrafos) que terminaron bien.
        long baseWords = 0;
        long baseInput = 0;
        long baseOutput = 0;
        BigDecimal baseCost = BigDecimal.ZERO;

        for (ChapterSummary chapter : storyChapters) {
            ChapterAdaptation adaptation = byChapter.get(chapter.id());
            List<AdaptationGeneration> attempts = adaptation == null ? List.of()
                    : byAdaptation.getOrDefault(adaptation.getId(), List.of());
            long in = 0;
            long out = 0;
            int succeeded = 0;
            BigDecimal cost = BigDecimal.ZERO;
            for (AdaptationGeneration g : attempts) {
                in += g.getInputTokens();
                out += g.getOutputTokens();
                cost = cost.add(g.getEstimatedCost());
                if (g.getInputTokens() > 0) {
                    models.add(g.getModel());
                }
                if (g.getStatus() == GenerationStatus.SUCCEEDED) {
                    succeeded++;
                    if (g.getSegmentsReused() == 0 && g.getSourceWords() > 0) {
                        baseWords += g.getSourceWords();
                        baseInput += g.getInputTokens();
                        baseOutput += g.getOutputTokens();
                        baseCost = baseCost.add(g.getEstimatedCost());
                    }
                }
            }
            String lastModel = attempts.stream().max(Comparator.comparing(AdaptationGeneration::getCreatedAt))
                    .map(AdaptationGeneration::getModel).orElse(null);
            boolean adapted = adaptation != null && adaptation.getCurrentRevisionId() != null;
            rows.add(new ChapterCost(chapter.id(), bookTitles.get(chapter.bookId()), chapter.title(),
                    chapter.wordCount(), adapted, attempts.size(), succeeded, in, out, cost, lastModel));
            totalWords += chapter.wordCount();
            if (!adapted) {
                pendingWords += chapter.wordCount();
            }
            input += in;
            output += out;
            count += attempts.size();
            total = total.add(cost);
        }

        BigDecimal perThousand = null;
        Long inPerThousand = null;
        Long outPerThousand = null;
        BigDecimal projected = null;
        if (baseWords > 0) {
            perThousand = baseCost.multiply(THOUSAND).divide(BigDecimal.valueOf(baseWords), MathContext.DECIMAL64)
                    .setScale(6, RoundingMode.HALF_UP);
            inPerThousand = Math.round(baseInput * 1000.0 / baseWords);
            outPerThousand = Math.round(baseOutput * 1000.0 / baseWords);
            projected = perThousand.multiply(BigDecimal.valueOf(pendingWords)).divide(THOUSAND, MathContext.DECIMAL64)
                    .setScale(4, RoundingMode.HALF_UP);
        }
        return new AdaptationCostReport(storyId, locale, rows, totalWords, count, input, output, total, perThousand,
                inPerThousand, outPerThousand, pendingWords, projected, List.copyOf(models),
                settings.pricesConfigured());
    }
}

package co.com.canalavuuna.usecase.adaptation;

import co.com.canalavuuna.model.adaptation.AdaptationGeneration;
import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.AdaptationServiceInfo;
import co.com.canalavuuna.model.adaptation.AdaptationSettings;
import co.com.canalavuuna.model.adaptation.ChapterAdaptation;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationDocumentCodec;
import co.com.canalavuuna.model.adaptation.gateways.AdaptationGenerationRepository;
import co.com.canalavuuna.model.adaptation.gateways.AiProvider;
import co.com.canalavuuna.model.adaptation.gateways.ChapterAdaptationRepository;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.exceptions.ChapterNotFoundException;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Pedir una adaptacion (la primera o una nueva propuesta): valida y registra la generacion en la peticion (los errores
 * llegan al panel) y la ejecuta en segundo plano. Responde enseguida con el intento, que el panel consulta.
 * <ul>
 *   <li>Sin proveedor configurado: 503. Capitulo vacio: 400. Demasiado largo: 413.</li>
 *   <li>Si ya hay una generacion activa para esa adaptacion, devuelve esa (no se duplica ni se cobra dos veces).</li>
 *   <li>Como mucho {@code maxGenerationsPerDay} generaciones en 24 h (429): tope de gasto.</li>
 * </ul>
 */
public class RequestAdaptationUseCase {

    static final Duration DAY = Duration.ofHours(24);

    private final ChapterAdaptationRepository adaptations;
    private final AdaptationGenerationRepository generations;
    private final ChapterRepository chapters;
    private final AdaptationDocumentCodec codec;
    private final AiProvider provider;
    private final GenerateAdaptationUseCase generate;
    private final AdaptationSettings settings;
    private final IdGenerator idGenerator;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public RequestAdaptationUseCase(ChapterAdaptationRepository adaptations, AdaptationGenerationRepository generations,
                                    ChapterRepository chapters, AdaptationDocumentCodec codec, AiProvider provider,
                                    GenerateAdaptationUseCase generate, AdaptationSettings settings,
                                    IdGenerator idGenerator, Clock clock) {
        this.adaptations = adaptations;
        this.generations = generations;
        this.chapters = chapters;
        this.codec = codec;
        this.provider = provider;
        this.generate = generate;
        this.settings = settings;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    /**
     * @param reuseUnchanged reutilizar la adaptacion vigente de los parrafos cuyo original no cambio (por defecto si)
     */
    public AdaptationGeneration request(UUID chapterId, String targetLocale, boolean reuseUnchanged) {
        String locale = AdaptationLocale.target(targetLocale);
        if (!provider.isConfigured()) {
            throw AdaptationException.notConfigured();
        }
        Chapter chapter = chapters.findById(chapterId).orElseThrow(ChapterNotFoundException::new);
        if (chapter.getWordCount() == 0) {
            throw AdaptationException.sourceEmpty();
        }
        int length = codec.segment(chapter.getContent()).units().stream()
                .mapToInt(u -> u.markup().length()).sum();
        if (length > settings.maxSourceCharacters()) {
            throw AdaptationException.sourceTooLarge(length + " > " + settings.maxSourceCharacters() + " characters");
        }
        Instant now = clock.instant();
        ChapterAdaptation adaptation = adaptations.findByChapterAndLocale(chapterId, locale)
                .orElseGet(() -> adaptations.createIfAbsent(
                        ChapterAdaptation.create(idGenerator.newId(), chapterId, locale, now)));

        var active = generations.findLatest(adaptation.getId()).filter(g -> g.getStatus().active());
        if (active.isPresent()) {
            return active.get();
        }
        if (generations.countCreatedSince(now.minus(DAY)) >= settings.maxGenerationsPerDay()) {
            throw AdaptationException.limitReached();
        }
        UUID generationId = idGenerator.newId();
        AdaptationGeneration queued = generations.enqueue(AdaptationGeneration.queue(generationId,
                adaptation.getId(), chapter.getVersion(), adaptation.getCurrentRevisionId(), reuseUnchanged,
                provider.name(), provider.model(), AdaptationPromptBuilder.PROMPT_VERSION, now));
        // Si otra peticion encolo una a la vez, se devuelve esa y no se lanza otra ejecucion.
        if (queued.getId().equals(generationId)) {
            generate.submit(queued.getId());
        }
        return queued;
    }

    public AdaptationServiceInfo info() {
        return new AdaptationServiceInfo(provider.isConfigured(), provider.name(), provider.model(),
                AdaptationLocale.SOURCE, AdaptationLocale.TARGETS, settings.maxGenerationsPerDay(),
                settings.pricesConfigured());
    }
}

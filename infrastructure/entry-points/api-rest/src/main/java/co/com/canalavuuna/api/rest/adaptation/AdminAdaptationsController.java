package co.com.canalavuuna.api.rest.adaptation;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.adaptation.dto.AdaptationRequest;
import co.com.canalavuuna.api.rest.adaptation.dto.AdaptationResponse;
import co.com.canalavuuna.api.rest.adaptation.dto.DraftRequest;
import co.com.canalavuuna.api.rest.adaptation.dto.GenerationResponse;
import co.com.canalavuuna.api.rest.adaptation.dto.GlossaryTermRequest;
import co.com.canalavuuna.api.rest.adaptation.dto.LockRequest;
import co.com.canalavuuna.api.rest.adaptation.dto.RegenerateRequest;
import co.com.canalavuuna.api.rest.adaptation.dto.ReviewRequest;
import co.com.canalavuuna.api.rest.adaptation.dto.RevisionRequest;
import co.com.canalavuuna.api.rest.adaptation.dto.RevisionResponse;
import co.com.canalavuuna.api.rest.adaptation.dto.RevisionSummaryResponse;
import co.com.canalavuuna.api.rest.adaptation.dto.SourceResponse;
import co.com.canalavuuna.api.rest.adaptation.dto.StyleGuideRequest;
import co.com.canalavuuna.api.rest.story.TiptapDocument;
import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.AdaptationOverview;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.model.story.exceptions.InvalidStoryException;
import co.com.canalavuuna.usecase.adaptation.ManageAdaptationsUseCase;
import co.com.canalavuuna.usecase.adaptation.ManageGlossaryUseCase;
import co.com.canalavuuna.usecase.adaptation.ManageStyleGuideUseCase;
import co.com.canalavuuna.usecase.adaptation.ReportAdaptationCostsUseCase;
import co.com.canalavuuna.usecase.adaptation.RequestAdaptationUseCase;
import co.com.canalavuuna.usecase.image.UploadStoryImageUseCase;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Adaptaciones de los capitulos (traduccion asistida por IA) desde el panel: solo administrador (SecurityConfig,
 * {@code /api/admin/**}). El español es siempre el original: nada de esto lo modifica.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminAdaptationsController {

    private final RequestAdaptationUseCase request;
    private final ManageAdaptationsUseCase manage;
    private final ManageGlossaryUseCase glossary;
    private final ManageStyleGuideUseCase styleGuides;
    private final ReportAdaptationCostsUseCase costs;
    private final UploadStoryImageUseCase images;

    public AdminAdaptationsController(RequestAdaptationUseCase request, ManageAdaptationsUseCase manage,
                                      ManageGlossaryUseCase glossary, ManageStyleGuideUseCase styleGuides,
                                      ReportAdaptationCostsUseCase costs, UploadStoryImageUseCase images) {
        this.request = request;
        this.manage = manage;
        this.glossary = glossary;
        this.styleGuides = styleGuides;
        this.costs = costs;
        this.images = images;
    }

    /** Proveedor, modelo e idiomas disponibles (nunca la clave). */
    @GetMapping("/adaptations/settings")
    public ResponseEntity<ResponseBuilder> settings() {
        return ResponseBuilder.success(request.info(), MessagesEnum.ADAPTATIONS_FETCHED);
    }

    // --- Adaptaciones de un capitulo ---

    @GetMapping("/chapters/{chapterId}/adaptations")
    public ResponseEntity<ResponseBuilder> forChapter(@PathVariable("chapterId") UUID chapterId) {
        return ResponseBuilder.success(manage.forChapter(chapterId).stream().map(AdaptationResponse::from).toList(),
                MessagesEnum.ADAPTATIONS_FETCHED);
    }

    /** Pide la adaptacion (o una nueva propuesta) a un idioma: 202 con el intento, que se consulta despues. */
    @PostMapping("/chapters/{chapterId}/adaptations")
    public ResponseEntity<ResponseBuilder> requestAdaptation(@PathVariable("chapterId") UUID chapterId,
                                                             @Valid @RequestBody AdaptationRequest body) {
        return ResponseBuilder.success(GenerationResponse.from(request.request(chapterId, body.locale(), body.reuse())),
                MessagesEnum.ADAPTATION_REQUESTED);
    }

    /** Primer borrador manual (crea la adaptacion si no existe): traducir a mano sin pedir nada a la IA. */
    @PostMapping("/chapters/{chapterId}/adaptation-drafts")
    public ResponseEntity<ResponseBuilder> createChapterDraft(@PathVariable("chapterId") UUID chapterId,
                                                              @Valid @RequestBody AdaptationRequest body) {
        return ResponseBuilder.success(RevisionResponse.from(manage.createDraftForChapter(chapterId, body.locale())),
                MessagesEnum.ADAPTATION_REVISION_CREATED);
    }

    @GetMapping("/adaptations/{adaptationId}")
    public ResponseEntity<ResponseBuilder> get(@PathVariable("adaptationId") UUID adaptationId) {
        return ResponseBuilder.success(AdaptationResponse.from(manage.overview(adaptationId)),
                MessagesEnum.ADAPTATION_FETCHED);
    }

    /** El original actual (español), de solo lectura, para la vista bilingue. */
    @GetMapping("/adaptations/{adaptationId}/source")
    public ResponseEntity<ResponseBuilder> source(@PathVariable("adaptationId") UUID adaptationId) {
        return ResponseBuilder.success(SourceResponse.from(manage.source(adaptationId)),
                MessagesEnum.ADAPTATION_FETCHED);
    }

    /** Otra propuesta (regenerar): misma regla que pedirla. Nunca sobrescribe la vigente ni las anteriores. */
    @PostMapping("/adaptations/{adaptationId}/generations")
    public ResponseEntity<ResponseBuilder> regenerate(@PathVariable("adaptationId") UUID adaptationId,
                                                      @Valid @RequestBody RegenerateRequest body) {
        AdaptationOverview overview = manage.overview(adaptationId);
        var adaptation = overview.adaptation();
        return ResponseBuilder.success(GenerationResponse.from(
                request.request(adaptation.getChapterId(), adaptation.getTargetLocale(), body.reuse())),
                MessagesEnum.ADAPTATION_REQUESTED);
    }

    @GetMapping("/adaptations/{adaptationId}/generations")
    public ResponseEntity<ResponseBuilder> generations(@PathVariable("adaptationId") UUID adaptationId) {
        return ResponseBuilder.success(manage.generations(adaptationId).stream().map(GenerationResponse::from)
                .toList(), MessagesEnum.ADAPTATION_GENERATION_FETCHED);
    }

    @GetMapping("/adaptation-generations/{generationId}")
    public ResponseEntity<ResponseBuilder> generation(@PathVariable("generationId") UUID generationId) {
        return ResponseBuilder.success(GenerationResponse.from(manage.generation(generationId)),
                MessagesEnum.ADAPTATION_GENERATION_FETCHED);
    }

    // --- Versiones editoriales ---

    @GetMapping("/adaptations/{adaptationId}/revisions")
    public ResponseEntity<ResponseBuilder> history(@PathVariable("adaptationId") UUID adaptationId) {
        return ResponseBuilder.success(manage.history(adaptationId).stream().map(RevisionSummaryResponse::from)
                .toList(), MessagesEnum.ADAPTATION_FETCHED);
    }

    @PostMapping("/adaptations/{adaptationId}/revisions")
    public ResponseEntity<ResponseBuilder> createDraft(@PathVariable("adaptationId") UUID adaptationId,
                                                       @RequestBody(required = false) DraftRequest body) {
        UUID base = body == null ? null : body.baseRevisionId();
        return ResponseBuilder.success(RevisionResponse.from(manage.createDraft(adaptationId, base)),
                MessagesEnum.ADAPTATION_REVISION_CREATED);
    }

    @GetMapping("/adaptation-revisions/{revisionId}")
    public ResponseEntity<ResponseBuilder> revision(@PathVariable("revisionId") UUID revisionId) {
        return ResponseBuilder.success(RevisionResponse.from(manage.revision(revisionId)),
                MessagesEnum.ADAPTATION_FETCHED);
    }

    /** Edicion manual: mismo esquema del editor que los capitulos (TiptapDocument). */
    @PutMapping("/adaptation-revisions/{revisionId}")
    public ResponseEntity<ResponseBuilder> edit(@PathVariable("revisionId") UUID revisionId,
                                                @Valid @RequestBody RevisionRequest body) {
        int words;
        try {
            words = TiptapDocument.validateAndCountWords(body.content(), images.imageUrlPrefix().orElse(null));
        } catch (InvalidStoryException e) {
            throw AdaptationException.invalid(e.getMessage());
        }
        return ResponseBuilder.success(RevisionResponse.from(manage.edit(revisionId, body.editVersion(),
                body.title(), body.content().toString(), words)), MessagesEnum.ADAPTATION_REVISION_SAVED);
    }

    @PostMapping("/adaptation-revisions/{revisionId}/approve")
    public ResponseEntity<ResponseBuilder> approve(@PathVariable("revisionId") UUID revisionId,
                                                   @Valid @RequestBody ReviewRequest body) {
        if (body.lockVersion() == null) {
            throw AdaptationException.invalid("lockVersion is required");
        }
        return ResponseBuilder.success(AdaptationResponse.from(manage.approve(revisionId, body.editVersion(),
                body.lockVersion())), MessagesEnum.ADAPTATION_APPROVED);
    }

    @PostMapping("/adaptation-revisions/{revisionId}/discard")
    public ResponseEntity<ResponseBuilder> discard(@PathVariable("revisionId") UUID revisionId,
                                                   @Valid @RequestBody ReviewRequest body) {
        return ResponseBuilder.success(RevisionSummaryResponse.from(manage.discard(revisionId, body.editVersion())),
                MessagesEnum.ADAPTATION_DISCARDED);
    }

    // --- Publicacion (explicita, independiente de la del español) ---

    @PostMapping("/adaptations/{adaptationId}/publish")
    public ResponseEntity<ResponseBuilder> publish(@PathVariable("adaptationId") UUID adaptationId,
                                                   @Valid @RequestBody LockRequest body) {
        return ResponseBuilder.success(AdaptationResponse.from(manage.publish(adaptationId, body.lockVersion())),
                MessagesEnum.ADAPTATION_PUBLISHED);
    }

    @PostMapping("/adaptations/{adaptationId}/unpublish")
    public ResponseEntity<ResponseBuilder> unpublish(@PathVariable("adaptationId") UUID adaptationId,
                                                     @Valid @RequestBody LockRequest body) {
        return ResponseBuilder.success(AdaptationResponse.from(manage.unpublish(adaptationId, body.lockVersion())),
                MessagesEnum.ADAPTATION_UNPUBLISHED);
    }

    // --- Costes ---

    /** Modelo, tokens y coste estimado por capitulo de un relato, y proyeccion de lo que falta por adaptar. */
    @GetMapping("/stories/{storyId}/adaptation-costs")
    public ResponseEntity<ResponseBuilder> costs(@PathVariable("storyId") UUID storyId,
                                                 @RequestParam(name = "locale", defaultValue = "en") String locale) {
        return ResponseBuilder.success(costs.report(storyId, locale), MessagesEnum.ADAPTATIONS_FETCHED);
    }

    // --- Glosario y guia de estilo ---

    @GetMapping("/adaptation-glossary")
    public ResponseEntity<ResponseBuilder> glossary(@RequestParam(name = "locale", defaultValue = "en") String locale) {
        return ResponseBuilder.success(glossary.list(locale), MessagesEnum.GLOSSARY_FETCHED);
    }

    @PostMapping("/adaptation-glossary")
    public ResponseEntity<ResponseBuilder> createTerm(@Valid @RequestBody GlossaryTermRequest body) {
        String locale = body.locale() == null ? AdaptationLocale.TARGETS.getFirst() : body.locale();
        return ResponseBuilder.success(glossary.create(locale, body.sourceTerm(), body.targetTerm(), body.treatment(),
                body.notes(), body.active()), MessagesEnum.GLOSSARY_TERM_SAVED);
    }

    @PutMapping("/adaptation-glossary/{termId}")
    public ResponseEntity<ResponseBuilder> updateTerm(@PathVariable("termId") UUID termId,
                                                      @Valid @RequestBody GlossaryTermRequest body) {
        return ResponseBuilder.success(glossary.update(termId, body.sourceTerm(), body.targetTerm(), body.treatment(),
                body.notes(), body.active()), MessagesEnum.GLOSSARY_TERM_SAVED);
    }

    @DeleteMapping("/adaptation-glossary/{termId}")
    public ResponseEntity<ResponseBuilder> deleteTerm(@PathVariable("termId") UUID termId) {
        glossary.delete(termId);
        return ResponseBuilder.success("", MessagesEnum.GLOSSARY_TERM_DELETED);
    }

    @GetMapping("/adaptation-style-guides/{locale}")
    public ResponseEntity<ResponseBuilder> styleGuide(@PathVariable("locale") String locale) {
        return ResponseBuilder.success(styleGuides.get(locale), MessagesEnum.STYLE_GUIDE_FETCHED);
    }

    @PutMapping("/adaptation-style-guides/{locale}")
    public ResponseEntity<ResponseBuilder> saveStyleGuide(@PathVariable("locale") String locale,
                                                          @Valid @RequestBody StyleGuideRequest body) {
        return ResponseBuilder.success(styleGuides.save(body.toGuide(locale)), MessagesEnum.STYLE_GUIDE_SAVED);
    }
}

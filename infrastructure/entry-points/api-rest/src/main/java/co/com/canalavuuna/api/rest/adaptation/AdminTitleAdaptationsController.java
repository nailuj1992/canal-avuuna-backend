package co.com.canalavuuna.api.rest.adaptation;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.adaptation.dto.LockRequest;
import co.com.canalavuuna.api.rest.adaptation.dto.TitleAdaptationResponse;
import co.com.canalavuuna.api.rest.adaptation.dto.TitleProposalRequest;
import co.com.canalavuuna.model.adaptation.AdaptationLocale;
import co.com.canalavuuna.model.adaptation.MetadataKind;
import co.com.canalavuuna.model.adaptation.exceptions.AdaptationException;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.usecase.adaptation.ManageMetadataAdaptationsUseCase;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.UUID;

/**
 * Traduccion de titulos y descripciones de relatos y libros desde el panel: solo administrador (SecurityConfig,
 * {@code /api/admin/**}). La IA solo propone; publicar es una accion explicita. El español no se modifica.
 * {@code kind}: {@code story} o {@code book}.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminTitleAdaptationsController {

    private final ManageMetadataAdaptationsUseCase titles;

    public AdminTitleAdaptationsController(ManageMetadataAdaptationsUseCase titles) {
        this.titles = titles;
    }

    /** El relato y sus libros, en orden de lectura, con su traduccion y sus generaciones. */
    @GetMapping("/stories/{storyId}/title-adaptations")
    public ResponseEntity<ResponseBuilder> forStory(@PathVariable("storyId") UUID storyId,
                                                    @RequestParam(name = "locale", defaultValue = "en") String locale) {
        String target = AdaptationLocale.target(locale);
        return ResponseBuilder.success(titles.overview(storyId, target).stream()
                .map(item -> TitleAdaptationResponse.from(item, target)).toList(),
                MessagesEnum.TITLE_ADAPTATIONS_FETCHED);
    }

    @PostMapping("/title-adaptations/{kind}/{entityId}/{locale}/generate")
    public ResponseEntity<ResponseBuilder> generate(@PathVariable("kind") String kind,
                                                    @PathVariable("entityId") UUID entityId,
                                                    @PathVariable("locale") String locale) {
        return ResponseBuilder.success(TitleAdaptationResponse.from(titles.generate(kind(kind), entityId, locale)),
                MessagesEnum.TITLE_ADAPTATION_GENERATED);
    }

    @PutMapping("/title-adaptations/{kind}/{entityId}/{locale}/proposal")
    public ResponseEntity<ResponseBuilder> saveProposal(@PathVariable("kind") String kind,
                                                        @PathVariable("entityId") UUID entityId,
                                                        @PathVariable("locale") String locale,
                                                        @Valid @RequestBody TitleProposalRequest body) {
        return ResponseBuilder.success(TitleAdaptationResponse.from(titles.saveProposal(kind(kind), entityId, locale,
                body.title(), body.description(), body.lockVersion())), MessagesEnum.TITLE_ADAPTATION_SAVED);
    }

    @PostMapping("/title-adaptations/{kind}/{entityId}/{locale}/publish")
    public ResponseEntity<ResponseBuilder> publish(@PathVariable("kind") String kind,
                                                   @PathVariable("entityId") UUID entityId,
                                                   @PathVariable("locale") String locale,
                                                   @Valid @RequestBody LockRequest body) {
        return ResponseBuilder.success(TitleAdaptationResponse.from(titles.publish(kind(kind), entityId, locale,
                body.lockVersion())), MessagesEnum.TITLE_ADAPTATION_PUBLISHED);
    }

    @PostMapping("/title-adaptations/{kind}/{entityId}/{locale}/discard")
    public ResponseEntity<ResponseBuilder> discard(@PathVariable("kind") String kind,
                                                   @PathVariable("entityId") UUID entityId,
                                                   @PathVariable("locale") String locale,
                                                   @Valid @RequestBody LockRequest body) {
        return ResponseBuilder.success(TitleAdaptationResponse.from(titles.discard(kind(kind), entityId, locale,
                body.lockVersion())), MessagesEnum.TITLE_ADAPTATION_DISCARDED);
    }

    @PostMapping("/title-adaptations/{kind}/{entityId}/{locale}/unpublish")
    public ResponseEntity<ResponseBuilder> unpublish(@PathVariable("kind") String kind,
                                                     @PathVariable("entityId") UUID entityId,
                                                     @PathVariable("locale") String locale,
                                                     @Valid @RequestBody LockRequest body) {
        return ResponseBuilder.success(TitleAdaptationResponse.from(titles.unpublish(kind(kind), entityId, locale,
                body.lockVersion())), MessagesEnum.TITLE_ADAPTATION_UNPUBLISHED);
    }

    private static MetadataKind kind(String value) {
        return switch (value == null ? "" : value.toLowerCase(Locale.ROOT)) {
            case "story" -> MetadataKind.STORY;
            case "book" -> MetadataKind.BOOK;
            default -> throw AdaptationException.invalid("kind must be story or book");
        };
    }
}

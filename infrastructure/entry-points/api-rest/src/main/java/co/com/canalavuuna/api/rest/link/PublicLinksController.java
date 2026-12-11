package co.com.canalavuuna.api.rest.link;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.link.dto.PublicLinkResponse;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.usecase.link.ListPublicLinksUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/** Lista publica de enlaces: sin sesion. */
@RestController
@RequestMapping("/api/public/links")
public class PublicLinksController {

    private final ListPublicLinksUseCase listPublicLinks;

    public PublicLinksController(ListPublicLinksUseCase listPublicLinks) {
        this.listPublicLinks = listPublicLinks;
    }

    @GetMapping
    public ResponseEntity<ResponseBuilder> list() {
        var links = listPublicLinks.execute().stream().map(PublicLinkResponse::from).toList();
        ResponseEntity<ResponseBuilder> response = ResponseBuilder.success(links, MessagesEnum.LINKS_FETCHED);
        // Cache corta: un cambio en el panel se ve en la pagina publica en menos de un minuto.
        return ResponseEntity.status(response.getStatusCode())
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic())
                .body(response.getBody());
    }
}

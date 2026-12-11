package co.com.canalavuuna.api.rest.link;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.link.dto.LinkRequest;
import co.com.canalavuuna.api.rest.link.dto.LinkResponse;
import co.com.canalavuuna.api.rest.link.dto.ReorderLinksRequest;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.usecase.link.CreateLinkUseCase;
import co.com.canalavuuna.usecase.link.DeleteLinkUseCase;
import co.com.canalavuuna.usecase.link.ListLinksUseCase;
import co.com.canalavuuna.usecase.link.ReorderLinksUseCase;
import co.com.canalavuuna.usecase.link.UpdateLinkUseCase;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Gestion de enlaces desde el panel (solo administrador, ver SecurityConfig). */
@RestController
@RequestMapping("/api/admin/links")
public class AdminLinksController {

    private final ListLinksUseCase listLinks;
    private final CreateLinkUseCase createLink;
    private final UpdateLinkUseCase updateLink;
    private final DeleteLinkUseCase deleteLink;
    private final ReorderLinksUseCase reorderLinks;

    public AdminLinksController(ListLinksUseCase listLinks, CreateLinkUseCase createLink,
                                UpdateLinkUseCase updateLink, DeleteLinkUseCase deleteLink,
                                ReorderLinksUseCase reorderLinks) {
        this.listLinks = listLinks;
        this.createLink = createLink;
        this.updateLink = updateLink;
        this.deleteLink = deleteLink;
        this.reorderLinks = reorderLinks;
    }

    @GetMapping
    public ResponseEntity<ResponseBuilder> list() {
        return ResponseBuilder.success(listLinks.execute().stream().map(LinkResponse::from).toList(),
                MessagesEnum.LINKS_FETCHED);
    }

    @PostMapping
    public ResponseEntity<ResponseBuilder> create(@Valid @RequestBody LinkRequest request) {
        return ResponseBuilder.success(LinkResponse.from(createLink.execute(request.toDraft())),
                MessagesEnum.LINK_CREATED);
    }

    @PutMapping("/{linkId}")
    public ResponseEntity<ResponseBuilder> update(@PathVariable("linkId") UUID linkId,
                                                  @Valid @RequestBody LinkRequest request) {
        return ResponseBuilder.success(LinkResponse.from(updateLink.execute(linkId, request.toDraft())),
                MessagesEnum.LINK_UPDATED);
    }

    @DeleteMapping("/{linkId}")
    public ResponseEntity<ResponseBuilder> delete(@PathVariable("linkId") UUID linkId) {
        deleteLink.execute(linkId);
        return ResponseBuilder.success("", MessagesEnum.LINK_DELETED);
    }

    @PutMapping("/order")
    public ResponseEntity<ResponseBuilder> reorder(@Valid @RequestBody ReorderLinksRequest request) {
        return ResponseBuilder.success(reorderLinks.execute(request.ids()).stream().map(LinkResponse::from).toList(),
                MessagesEnum.LINKS_REORDERED);
    }
}

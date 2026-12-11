package co.com.canalavuuna.usecase.link;

import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.link.gateways.SocialLinkRepository;

import java.util.List;

/** Lista de la pagina publica: solo los enlaces visibles, en su orden. */
public class ListPublicLinksUseCase {

    private final SocialLinkRepository repository;

    public ListPublicLinksUseCase(SocialLinkRepository repository) {
        this.repository = repository;
    }

    public List<SocialLink> execute() {
        return repository.findAllOrdered().stream().filter(SocialLink::isVisible).toList();
    }
}

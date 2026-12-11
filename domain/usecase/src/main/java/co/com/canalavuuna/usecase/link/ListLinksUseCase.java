package co.com.canalavuuna.usecase.link;

import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.link.gateways.SocialLinkRepository;

import java.util.List;

/** Lista del panel: todos los enlaces, ocultos incluidos, en su orden. */
public class ListLinksUseCase {

    private final SocialLinkRepository repository;

    public ListLinksUseCase(SocialLinkRepository repository) {
        this.repository = repository;
    }

    public List<SocialLink> execute() {
        return repository.findAllOrdered();
    }
}

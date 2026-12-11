package co.com.canalavuuna.usecase.link;

import co.com.canalavuuna.model.link.exceptions.LinkNotFoundException;
import co.com.canalavuuna.model.link.gateways.SocialLinkRepository;

import java.util.UUID;

/** Borra un enlace. Los huecos que deja en las posiciones no importan: solo cuenta el orden relativo. */
public class DeleteLinkUseCase {

    private final SocialLinkRepository repository;

    public DeleteLinkUseCase(SocialLinkRepository repository) {
        this.repository = repository;
    }

    public void execute(UUID linkId) {
        if (repository.findById(linkId).isEmpty()) {
            throw new LinkNotFoundException();
        }
        repository.deleteById(linkId);
    }
}

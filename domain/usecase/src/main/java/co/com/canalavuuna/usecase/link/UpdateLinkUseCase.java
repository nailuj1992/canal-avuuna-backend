package co.com.canalavuuna.usecase.link;

import co.com.canalavuuna.model.link.LinkDraft;
import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.link.exceptions.LinkNotFoundException;
import co.com.canalavuuna.model.link.gateways.SocialLinkRepository;

import java.time.Clock;
import java.util.UUID;

/** Reemplaza los datos editables de un enlace; su posicion no cambia. */
public class UpdateLinkUseCase {

    private final SocialLinkRepository repository;
    private final Clock clock;

    public UpdateLinkUseCase(SocialLinkRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public SocialLink execute(UUID linkId, LinkDraft draft) {
        SocialLink link = repository.findById(linkId).orElseThrow(LinkNotFoundException::new);
        link.update(draft, clock.instant());
        return repository.save(link);
    }
}

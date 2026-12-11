package co.com.canalavuuna.usecase.link;

import co.com.canalavuuna.model.link.LinkDraft;
import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.link.gateways.SocialLinkRepository;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;

import java.time.Clock;

/** Crea un enlace al final de la lista. */
public class CreateLinkUseCase {

    private final SocialLinkRepository repository;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public CreateLinkUseCase(SocialLinkRepository repository, IdGenerator idGenerator, Clock clock) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public SocialLink execute(LinkDraft draft) {
        int nextPosition = repository.findAllOrdered().stream()
                .mapToInt(SocialLink::getPosition).max().orElse(-1) + 1;
        return repository.save(SocialLink.create(idGenerator.newId(), draft, nextPosition, clock.instant()));
    }
}

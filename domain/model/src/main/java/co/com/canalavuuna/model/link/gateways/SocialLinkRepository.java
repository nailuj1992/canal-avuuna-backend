package co.com.canalavuuna.model.link.gateways;

import co.com.canalavuuna.model.link.SocialLink;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SocialLinkRepository {

    /** Todos los enlaces, ordenados por posicion (y por fecha de creacion en caso de empate). */
    List<SocialLink> findAllOrdered();

    Optional<SocialLink> findById(UUID id);

    SocialLink save(SocialLink link);

    void saveAll(List<SocialLink> links);

    void deleteById(UUID id);
}

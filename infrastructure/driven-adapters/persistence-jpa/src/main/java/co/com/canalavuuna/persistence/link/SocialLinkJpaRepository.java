package co.com.canalavuuna.persistence.link;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SocialLinkJpaRepository extends JpaRepository<SocialLinkEntity, UUID> {

    List<SocialLinkEntity> findAllByOrderByPositionAscCreatedAtAsc();
}

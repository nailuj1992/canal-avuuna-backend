package co.com.canalavuuna.persistence.story;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StoryJpaRepository extends JpaRepository<StoryEntity, UUID> {

    List<StoryEntity> findAllByOrderByPositionAscCreatedAtAsc();

    Optional<StoryEntity> findBySlug(String slug);
}

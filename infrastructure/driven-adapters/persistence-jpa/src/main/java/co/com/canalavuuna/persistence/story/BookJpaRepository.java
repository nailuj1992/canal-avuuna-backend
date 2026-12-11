package co.com.canalavuuna.persistence.story;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookJpaRepository extends JpaRepository<BookEntity, UUID> {

    List<BookEntity> findByStoryIdOrderByPositionAscCreatedAtAsc(UUID storyId);

    Optional<BookEntity> findByStoryIdAndSlug(UUID storyId, String slug);
}

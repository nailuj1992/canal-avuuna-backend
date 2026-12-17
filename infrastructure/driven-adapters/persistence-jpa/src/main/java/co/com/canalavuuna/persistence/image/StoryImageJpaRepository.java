package co.com.canalavuuna.persistence.image;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface StoryImageJpaRepository extends JpaRepository<StoryImageEntity, UUID> {

    List<StoryImageEntity> findBySha256InOrderByCreatedAtAsc(Collection<String> sha256);
}

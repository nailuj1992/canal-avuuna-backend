package co.com.canalavuuna.persistence.image;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StoryImageJpaRepository extends JpaRepository<StoryImageEntity, UUID> {
}

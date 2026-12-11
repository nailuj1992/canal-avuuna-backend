package co.com.canalavuuna.model.story.gateways;

import co.com.canalavuuna.model.story.Story;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StoryRepository {

    List<Story> findAllOrdered();

    Optional<Story> findById(UUID id);

    Optional<Story> findBySlug(String slug);

    Story save(Story story);

    void saveAll(List<Story> stories);

    void deleteById(UUID id);
}

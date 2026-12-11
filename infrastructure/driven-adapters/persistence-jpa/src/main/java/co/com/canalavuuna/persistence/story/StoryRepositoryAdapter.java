package co.com.canalavuuna.persistence.story;

import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.gateways.StoryRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class StoryRepositoryAdapter implements StoryRepository {

    private final StoryJpaRepository jpa;

    public StoryRepositoryAdapter(StoryJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Story> findAllOrdered() {
        return jpa.findAllByOrderByPositionAscCreatedAtAsc().stream().map(StoryRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Story> findById(UUID id) {
        return jpa.findById(id).map(StoryRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Story> findBySlug(String slug) {
        return jpa.findBySlug(slug).map(StoryRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public Story save(Story story) {
        StoryEntity entity = jpa.findById(story.getId()).orElseGet(StoryEntity::new);
        copy(story, entity);
        return toDomain(jpa.save(entity));
    }

    @Override
    @Transactional
    public void saveAll(List<Story> stories) {
        Map<UUID, StoryEntity> existing = jpa.findAllById(stories.stream().map(Story::getId).toList()).stream()
                .collect(Collectors.toMap(StoryEntity::getId, Function.identity()));
        jpa.saveAll(stories.stream().map(s -> {
            StoryEntity entity = existing.getOrDefault(s.getId(), new StoryEntity());
            copy(s, entity);
            return entity;
        }).toList());
    }

    @Override
    @Transactional
    public void deleteById(UUID id) {
        jpa.deleteById(id);
    }

    private static void copy(Story story, StoryEntity entity) {
        entity.setId(story.getId());
        entity.setTitle(story.getTitle());
        entity.setSlug(story.getSlug());
        entity.setDescription(story.getDescription());
        entity.setPosition(story.getPosition());
        entity.setCreatedAt(story.getCreatedAt());
        entity.setUpdatedAt(story.getUpdatedAt());
    }

    static Story toDomain(StoryEntity e) {
        return Story.builder().id(e.getId()).title(e.getTitle()).slug(e.getSlug()).description(e.getDescription())
                .position(e.getPosition()).createdAt(e.getCreatedAt()).updatedAt(e.getUpdatedAt()).build();
    }
}

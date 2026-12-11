package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.shared.gateways.IdGenerator;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryDraft;
import co.com.canalavuuna.model.story.exceptions.SlugInUseException;
import co.com.canalavuuna.model.story.exceptions.StoryNotEmptyException;
import co.com.canalavuuna.model.story.exceptions.StoryNotFoundException;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Alta, edicion, borrado y orden de los relatos (panel). */
public class ManageStoriesUseCase {

    private final StoryRepository stories;
    private final BookRepository books;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public ManageStoriesUseCase(StoryRepository stories, BookRepository books, IdGenerator idGenerator, Clock clock) {
        this.stories = stories;
        this.books = books;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public Story create(StoryDraft draft) {
        requireFreeSlug(draft.slug(), null);
        int next = stories.findAllOrdered().stream().mapToInt(Story::getPosition).max().orElse(-1) + 1;
        return stories.save(Story.create(idGenerator.newId(), draft, next, clock.instant()));
    }

    public Story update(UUID storyId, StoryDraft draft) {
        Story story = stories.findById(storyId).orElseThrow(StoryNotFoundException::new);
        requireFreeSlug(draft.slug(), storyId);
        story.update(draft, clock.instant());
        return stories.save(story);
    }

    /** Solo relatos sin libros: nada se borra en cascada. */
    public void delete(UUID storyId) {
        stories.findById(storyId).orElseThrow(StoryNotFoundException::new);
        if (!books.findByStory(storyId).isEmpty()) {
            throw new StoryNotEmptyException();
        }
        stories.deleteById(storyId);
    }

    public List<Story> reorder(List<UUID> orderedIds) {
        List<Story> ordered = Ordering.apply(stories.findAllOrdered(), orderedIds, Story::getId);
        Instant now = clock.instant();
        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).moveTo(i, now);
        }
        stories.saveAll(ordered);
        return ordered;
    }

    private void requireFreeSlug(String slug, UUID exceptId) {
        stories.findBySlug(slug).filter(other -> !other.getId().equals(exceptId)).ifPresent(other -> {
            throw new SlugInUseException();
        });
    }
}

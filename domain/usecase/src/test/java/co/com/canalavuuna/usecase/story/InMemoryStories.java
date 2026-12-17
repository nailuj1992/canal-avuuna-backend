package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Repositorios en memoria para probar los casos de uso de relatos. */
final class InMemoryStories {

    final Map<UUID, Story> stories = new LinkedHashMap<>();
    final Map<UUID, Book> books = new LinkedHashMap<>();

    final StoryRepository storyRepository = new StoryRepository() {
        @Override
        public List<Story> findAllOrdered() {
            return stories.values().stream().sorted(Comparator.comparingInt(Story::getPosition)).toList();
        }

        @Override
        public Optional<Story> findById(UUID id) {
            return Optional.ofNullable(stories.get(id));
        }

        @Override
        public Optional<Story> findBySlug(String slug) {
            return stories.values().stream().filter(s -> s.getSlug().equals(slug)).findFirst();
        }

        @Override
        public Story save(Story story) {
            stories.put(story.getId(), story);
            return story;
        }

        @Override
        public void saveAll(List<Story> all) {
            all.forEach(this::save);
        }

        @Override
        public void deleteById(UUID id) {
            stories.remove(id);
        }
    };
    final Map<UUID, Chapter> chapters = new LinkedHashMap<>();
    /** announced_at por capitulo: como en la base, {@code save} no lo toca. */
    final Map<UUID, Instant> announced = new HashMap<>();

    final BookRepository bookRepository = new BookRepository() {
        @Override
        public List<Book> findAll() {
            return List.copyOf(books.values());
        }

        @Override
        public List<Book> findByStory(UUID storyId) {
            return books.values().stream().filter(b -> b.getStoryId().equals(storyId))
                    .sorted(Comparator.comparingInt(Book::getPosition)).toList();
        }

        @Override
        public Optional<Book> findById(UUID id) {
            return Optional.ofNullable(books.get(id));
        }

        @Override
        public Optional<Book> findByStoryAndSlug(UUID storyId, String slug) {
            return books.values().stream().filter(b -> b.getStoryId().equals(storyId) && b.getSlug().equals(slug))
                    .findFirst();
        }

        @Override
        public Book save(Book book) {
            books.put(book.getId(), book);
            return book;
        }

        @Override
        public void saveAll(List<Book> all) {
            all.forEach(this::save);
        }

        @Override
        public void deleteById(UUID id) {
            books.remove(id);
        }
    };

    /** Otra peticion que escribe justo antes de la proxima escritura de texto o publicacion (una sola vez). */
    Runnable beforeWrite = () -> { };

    private void runBeforeWrite() {
        Runnable hook = beforeWrite;
        beforeWrite = () -> { };
        hook.run();
    }

    /** Copia de un capitulo con otra publicacion y posicion (como si se leyera de la base). */
    static Chapter copy(Chapter c, Instant publishAt, int position) {
        return Chapter.builder().id(c.getId()).bookId(c.getBookId()).title(c.getTitle()).slug(c.getSlug())
                .content(c.getContent()).wordCount(c.getWordCount()).position(position).publishAt(publishAt)
                .version(c.getVersion()).createdAt(c.getCreatedAt()).updatedAt(c.getUpdatedAt()).build();
    }

    final ChapterRepository chapterRepository = new ChapterRepository() {
        @Override
        public List<ChapterSummary> findAllSummaries() {
            return chapters.values().stream().sorted(Comparator.comparingInt(Chapter::getPosition))
                    .map(ChapterSummary::of).toList();
        }

        @Override
        public List<ChapterSummary> findSummariesByBook(UUID bookId) {
            return findAllSummaries().stream().filter(c -> c.bookId().equals(bookId)).toList();
        }

        @Override
        public List<Chapter> findAll() {
            return chapters.values().stream().sorted(Comparator.comparingInt(Chapter::getPosition)).toList();
        }

        @Override
        public List<Chapter> findByBook(UUID bookId) {
            return findAll().stream().filter(c -> c.getBookId().equals(bookId)).toList();
        }

        @Override
        public Optional<Chapter> findById(UUID id) {
            // Una copia, como si se leyera de la base: cambiarla no cambia lo guardado.
            return Optional.ofNullable(chapters.get(id)).map(c -> copy(c, c.getPublishAt(), c.getPosition()));
        }

        @Override
        public Optional<Chapter> findByBookAndSlug(UUID bookId, String slug) {
            return chapters.values().stream()
                    .filter(c -> c.getBookId().equals(bookId) && c.getSlug().equals(slug)).findFirst();
        }

        @Override
        public Chapter save(Chapter chapter) {
            chapters.put(chapter.getId(), chapter);
            return chapter;
        }

        @Override
        public boolean saveText(Chapter chapter, int expectedVersion) {
            runBeforeWrite();
            Chapter stored = chapters.get(chapter.getId());
            if (stored == null || stored.getVersion() != expectedVersion
                    || (stored.getPublishAt() != null && chapter.getWordCount() == 0)) {
                return false;
            }
            chapters.put(chapter.getId(), copy(chapter, stored.getPublishAt(), stored.getPosition()));
            return true;
        }

        @Override
        public boolean savePublication(Chapter chapter, Instant previousPublishAt) {
            runBeforeWrite();
            Chapter stored = chapters.get(chapter.getId());
            if (stored == null || !Objects.equals(stored.getPublishAt(), previousPublishAt)
                    || (chapter.getPublishAt() != null && stored.getWordCount() == 0)) {
                return false;
            }
            chapters.put(chapter.getId(), Chapter.builder().id(stored.getId()).bookId(stored.getBookId())
                    .title(stored.getTitle()).slug(stored.getSlug()).content(stored.getContent())
                    .wordCount(stored.getWordCount()).position(stored.getPosition())
                    .publishAt(chapter.getPublishAt()).version(stored.getVersion())
                    .createdAt(stored.getCreatedAt()).updatedAt(chapter.getUpdatedAt()).build());
            return true;
        }

        @Override
        public void savePositions(List<Chapter> all) {
            all.forEach(this::save);
        }

        @Override
        public void deleteById(UUID id) {
            chapters.remove(id);
        }

        @Override
        public List<ChapterSummary> findUnannounced(Instant now, int limit) {
            return chapters.values().stream()
                    .filter(c -> c.getPublishAt() != null && !c.getPublishAt().isAfter(now))
                    .filter(c -> !announced.containsKey(c.getId()))
                    .sorted(Comparator.comparing(Chapter::getPublishAt).thenComparingInt(Chapter::getPosition))
                    .limit(limit).map(ChapterSummary::of).toList();
        }

        @Override
        public void markAnnounced(UUID id, Instant announcedAt) {
            if (chapters.containsKey(id)) {
                announced.put(id, announcedAt);
            }
        }
    };
}

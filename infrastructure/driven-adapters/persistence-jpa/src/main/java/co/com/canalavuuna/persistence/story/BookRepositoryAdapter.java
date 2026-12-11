package co.com.canalavuuna.persistence.story;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
public class BookRepositoryAdapter implements BookRepository {

    private final BookJpaRepository jpa;

    public BookRepositoryAdapter(BookJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Book> findAll() {
        return jpa.findAll().stream().map(BookRepositoryAdapter::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Book> findByStory(UUID storyId) {
        return jpa.findByStoryIdOrderByPositionAscCreatedAtAsc(storyId).stream().map(BookRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Book> findById(UUID id) {
        return jpa.findById(id).map(BookRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Book> findByStoryAndSlug(UUID storyId, String slug) {
        return jpa.findByStoryIdAndSlug(storyId, slug).map(BookRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public Book save(Book book) {
        BookEntity entity = jpa.findById(book.getId()).orElseGet(BookEntity::new);
        copy(book, entity);
        return toDomain(jpa.save(entity));
    }

    @Override
    @Transactional
    public void saveAll(List<Book> books) {
        Map<UUID, BookEntity> existing = jpa.findAllById(books.stream().map(Book::getId).toList()).stream()
                .collect(Collectors.toMap(BookEntity::getId, Function.identity()));
        jpa.saveAll(books.stream().map(b -> {
            BookEntity entity = existing.getOrDefault(b.getId(), new BookEntity());
            copy(b, entity);
            return entity;
        }).toList());
    }

    @Override
    @Transactional
    public void deleteById(UUID id) {
        jpa.deleteById(id);
    }

    private static void copy(Book book, BookEntity entity) {
        entity.setId(book.getId());
        entity.setStoryId(book.getStoryId());
        entity.setKind(book.getKind());
        entity.setTitle(book.getTitle());
        entity.setSlug(book.getSlug());
        entity.setDescription(book.getDescription());
        entity.setPosition(book.getPosition());
        entity.setCreatedAt(book.getCreatedAt());
        entity.setUpdatedAt(book.getUpdatedAt());
    }

    static Book toDomain(BookEntity e) {
        return Book.builder().id(e.getId()).storyId(e.getStoryId()).kind(e.getKind()).title(e.getTitle()).slug(e.getSlug())
                .description(e.getDescription()).position(e.getPosition()).createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt()).build();
    }
}

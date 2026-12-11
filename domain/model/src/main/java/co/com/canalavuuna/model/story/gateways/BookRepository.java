package co.com.canalavuuna.model.story.gateways;

import co.com.canalavuuna.model.story.Book;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookRepository {

    /** Libros de todos los relatos (sin orden particular). */
    List<Book> findAll();

    List<Book> findByStory(UUID storyId);

    Optional<Book> findById(UUID id);

    Optional<Book> findByStoryAndSlug(UUID storyId, String slug);

    Book save(Book book);

    void saveAll(List<Book> books);

    void deleteById(UUID id);
}

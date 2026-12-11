package co.com.canalavuuna.api.rest.story;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.story.dto.AdminBookResponse;
import co.com.canalavuuna.api.rest.story.dto.AdminChapterResponse;
import co.com.canalavuuna.api.rest.story.dto.AdminChapterSummaryResponse;
import co.com.canalavuuna.api.rest.story.dto.BookRequest;
import co.com.canalavuuna.api.rest.story.dto.ChapterRequest;
import co.com.canalavuuna.api.rest.story.dto.OrderRequest;
import co.com.canalavuuna.api.rest.story.dto.PublicationRequest;
import co.com.canalavuuna.api.rest.story.dto.AdminStoryResponse;
import co.com.canalavuuna.api.rest.story.dto.StoryRequest;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.StoryExport;
import co.com.canalavuuna.usecase.story.ExportStoryUseCase;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.model.story.exceptions.InvalidStoryException;
import co.com.canalavuuna.usecase.image.UploadStoryImageUseCase;
import co.com.canalavuuna.usecase.story.ListStoriesForAdminUseCase;
import co.com.canalavuuna.usecase.story.ManageBooksUseCase;
import co.com.canalavuuna.usecase.story.ManageChaptersUseCase;
import co.com.canalavuuna.usecase.story.ManageStoriesUseCase;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/** Relatos, libros y capitulos desde el panel (solo administrador, ver SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
public class AdminStoriesController {

    private final ListStoriesForAdminUseCase listStories;
    private final ManageStoriesUseCase stories;
    private final ManageBooksUseCase books;
    private final ManageChaptersUseCase chapters;
    private final UploadStoryImageUseCase images;
    private final ExportStoryUseCase export;
    private final Clock clock;

    public AdminStoriesController(ListStoriesForAdminUseCase listStories, ManageStoriesUseCase stories,
                                  ManageBooksUseCase books, ManageChaptersUseCase chapters,
                                  UploadStoryImageUseCase images, ExportStoryUseCase export, Clock clock) {
        this.listStories = listStories;
        this.stories = stories;
        this.books = books;
        this.chapters = chapters;
        this.images = images;
        this.export = export;
        this.clock = clock;
    }

    private AdminChapterResponse response(Chapter chapter) {
        return AdminChapterResponse.from(chapter, chapters.bookOf(chapter).getStoryId(), clock.instant());
    }

    private String imagePrefix() {
        return images.imageUrlPrefix().orElse(null);
    }

    @GetMapping("/stories")
    public ResponseEntity<ResponseBuilder> list() {
        var now = clock.instant();
        return ResponseBuilder.success(listStories.execute().stream().map(s -> AdminStoryResponse.from(s, now))
                .toList(), MessagesEnum.STORIES_FETCHED);
    }

    /** El relato entero en Markdown, con borradores y programados marcados (respaldo legible). */
    @GetMapping("/stories/{storyId}/export")
    public ResponseEntity<byte[]> exportStory(@PathVariable("storyId") UUID storyId) {
        StoryExport story = export.execute(storyId);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "markdown", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(StoryMarkdownExport.fileName(story), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(StoryMarkdownExport.render(story, clock.instant()).getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/stories")
    public ResponseEntity<ResponseBuilder> createStory(@Valid @RequestBody StoryRequest request) {
        return ResponseBuilder.success(AdminStoryResponse.of(stories.create(request.toDraft()), List.of()),
                MessagesEnum.STORY_CREATED);
    }

    @PutMapping("/stories/order")
    public ResponseEntity<ResponseBuilder> reorderStories(@Valid @RequestBody OrderRequest request) {
        stories.reorder(request.ids());
        return ResponseBuilder.success("", MessagesEnum.STORIES_REORDERED);
    }

    @PutMapping("/stories/{storyId}")
    public ResponseEntity<ResponseBuilder> updateStory(@PathVariable("storyId") UUID storyId,
                                                       @Valid @RequestBody StoryRequest request) {
        return ResponseBuilder.success(AdminStoryResponse.of(stories.update(storyId, request.toDraft()), List.of()),
                MessagesEnum.STORY_UPDATED);
    }

    @DeleteMapping("/stories/{storyId}")
    public ResponseEntity<ResponseBuilder> deleteStory(@PathVariable("storyId") UUID storyId) {
        stories.delete(storyId);
        return ResponseBuilder.success("", MessagesEnum.STORY_DELETED);
    }

    @PostMapping("/stories/{storyId}/books")
    public ResponseEntity<ResponseBuilder> createBook(@PathVariable("storyId") UUID storyId,
                                                      @Valid @RequestBody BookRequest request) {
        return ResponseBuilder.success(AdminBookResponse.of(books.create(storyId, request.toDraft()), List.of()),
                MessagesEnum.BOOK_CREATED);
    }

    @PutMapping("/stories/{storyId}/books/order")
    public ResponseEntity<ResponseBuilder> reorderBooks(@PathVariable("storyId") UUID storyId,
                                                        @Valid @RequestBody OrderRequest request) {
        books.reorder(storyId, request.ids());
        return ResponseBuilder.success("", MessagesEnum.BOOKS_REORDERED);
    }

    @PutMapping("/books/{bookId}")
    public ResponseEntity<ResponseBuilder> updateBook(@PathVariable("bookId") UUID bookId,
                                                      @Valid @RequestBody BookRequest request) {
        return ResponseBuilder.success(AdminBookResponse.of(books.update(bookId, request.toDraft()), List.of()),
                MessagesEnum.BOOK_UPDATED);
    }

    @DeleteMapping("/books/{bookId}")
    public ResponseEntity<ResponseBuilder> deleteBook(@PathVariable("bookId") UUID bookId) {
        books.delete(bookId);
        return ResponseBuilder.success("", MessagesEnum.BOOK_DELETED);
    }

    @PostMapping("/books/{bookId}/chapters")
    public ResponseEntity<ResponseBuilder> createChapter(@PathVariable("bookId") UUID bookId,
                                                         @Valid @RequestBody ChapterRequest request) {
        return ResponseBuilder.success(response(chapters.create(bookId, request.toDraft(imagePrefix()))),
                MessagesEnum.CHAPTER_CREATED);
    }

    @PutMapping("/books/{bookId}/chapters/order")
    public ResponseEntity<ResponseBuilder> reorderChapters(@PathVariable("bookId") UUID bookId,
                                                           @Valid @RequestBody OrderRequest request) {
        var now = clock.instant();
        return ResponseBuilder.success(chapters.reorder(bookId, request.ids()).stream()
                .map(c -> AdminChapterSummaryResponse.from(c, now)).toList(), MessagesEnum.CHAPTERS_REORDERED);
    }

    @GetMapping("/chapters/{chapterId}")
    public ResponseEntity<ResponseBuilder> getChapter(@PathVariable("chapterId") UUID chapterId) {
        return ResponseBuilder.success(response(chapters.get(chapterId)), MessagesEnum.CHAPTER_FETCHED);
    }

    @PutMapping("/chapters/{chapterId}")
    public ResponseEntity<ResponseBuilder> updateChapter(@PathVariable("chapterId") UUID chapterId,
                                                         @Valid @RequestBody ChapterRequest request) {
        if (request.version() == null) {
            throw new InvalidStoryException("version is required");
        }
        return ResponseBuilder.success(
                response(chapters.update(chapterId, request.version(), request.toDraft(imagePrefix()))),
                MessagesEnum.CHAPTER_UPDATED);
    }

    @PutMapping("/chapters/{chapterId}/publication")
    public ResponseEntity<ResponseBuilder> publication(@PathVariable("chapterId") UUID chapterId,
                                                       @Valid @RequestBody PublicationRequest request) {
        return ResponseBuilder.success(
                response(chapters.changePublication(chapterId, request.mode(), request.publishAt())),
                MessagesEnum.CHAPTER_PUBLICATION_UPDATED);
    }

    @DeleteMapping("/chapters/{chapterId}")
    public ResponseEntity<ResponseBuilder> deleteChapter(@PathVariable("chapterId") UUID chapterId) {
        chapters.delete(chapterId);
        return ResponseBuilder.success("", MessagesEnum.CHAPTER_DELETED);
    }
}

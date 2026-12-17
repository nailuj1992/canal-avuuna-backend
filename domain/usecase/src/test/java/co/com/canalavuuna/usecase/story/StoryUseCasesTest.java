package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookDraft;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterDraft;
import co.com.canalavuuna.model.story.ChapterStatus;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryDraft;
import co.com.canalavuuna.model.story.exceptions.BookNotEmptyException;
import co.com.canalavuuna.model.story.exceptions.ChapterNotFoundException;
import co.com.canalavuuna.model.story.exceptions.ChapterVersionConflictException;
import co.com.canalavuuna.model.story.exceptions.DuplicateBookKindException;
import co.com.canalavuuna.model.story.exceptions.StoryNotEmptyException;
import co.com.canalavuuna.model.story.exceptions.StoryNotFoundException;
import co.com.canalavuuna.model.story.exceptions.EmptyChapterException;
import co.com.canalavuuna.model.story.exceptions.InvalidStoryException;
import co.com.canalavuuna.model.story.exceptions.ScheduleInPastException;
import co.com.canalavuuna.model.story.exceptions.SlugInUseException;
import co.com.canalavuuna.model.story.exceptions.StoryOrderMismatchException;
import co.com.canalavuuna.usecase.story.ManageChaptersUseCase.PublicationMode;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StoryUseCasesTest {

    private static final String TEXT = "{\"type\":\"doc\"}";
    private final StepClock clock = new StepClock(Instant.parse("2026-12-10T10:00:00Z"));
    private final InMemoryStories store = new InMemoryStories();
    private final ManageStoriesUseCase stories = new ManageStoriesUseCase(store.storyRepository,
            store.bookRepository, UUID::randomUUID, clock);
    private final ManageBooksUseCase books = new ManageBooksUseCase(store.storyRepository, store.bookRepository,
            store.chapterRepository, UUID::randomUUID, clock);
    private final ManageChaptersUseCase chapters = new ManageChaptersUseCase(store.bookRepository,
            store.chapterRepository, UUID::randomUUID, clock);
    private final ReadStoriesUseCase read = new ReadStoriesUseCase(store.storyRepository, store.bookRepository,
            store.chapterRepository, clock);
    private final Story saga = stories.create(new StoryDraft("El Legado de la Luz", "saga", null));

    private Book book(String slug) {
        return book(saga, BookKind.BOOK, slug);
    }

    private Book book(Story story, BookKind kind, String slug) {
        return books.create(story.getId(), new BookDraft(kind, "Libro " + slug, slug, null));
    }

    private Chapter chapter(Book book, String slug, int words) {
        return chapters.create(book.getId(), new ChapterDraft("Capitulo " + slug, slug, TEXT, words));
    }

    @Test
    void newChaptersAreDraftsAndInvisible() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 100);

        assertThat(chapter.statusAt(clock.instant())).isEqualTo(ChapterStatus.DRAFT);
        assertThat(read.index()).isEmpty();
        assertThatThrownBy(() -> read.chapter("saga", "libro-1", "cap-1")).isInstanceOf(ChapterNotFoundException.class);
    }

    @Test
    void scheduledChapterAppearsOnlyWhenItsTimeComes() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 100);
        Instant at = clock.instant().plus(Duration.ofDays(2));

        Chapter scheduled = chapters.changePublication(chapter.getId(), PublicationMode.SCHEDULE, at);

        assertThat(scheduled.statusAt(clock.instant())).isEqualTo(ChapterStatus.SCHEDULED);
        assertThat(read.index()).isEmpty();
        assertThatThrownBy(() -> read.chapter("saga", "libro-1", "cap-1")).isInstanceOf(ChapterNotFoundException.class);

        clock.advance(Duration.ofDays(2));

        assertThat(read.index()).singleElement().satisfies(st -> assertThat(st.books()).singleElement()
                .satisfies(b -> assertThat(b.chapters()).hasSize(1)));
        assertThat(read.chapter("saga", "libro-1", "cap-1").chapter().getId()).isEqualTo(chapter.getId());
    }

    @Test
    void cannotScheduleInThePastOrPublishEmptyChapters() {
        Book book = book("libro-1");
        Chapter withText = chapter(book, "cap-1", 10);
        Chapter empty = chapter(book, "cap-2", 0);

        assertThatThrownBy(() -> chapters.changePublication(withText.getId(), PublicationMode.SCHEDULE,
                clock.instant().minusSeconds(1))).isInstanceOf(ScheduleInPastException.class);
        assertThatThrownBy(() -> chapters.changePublication(empty.getId(), PublicationMode.NOW, null))
                .isInstanceOf(EmptyChapterException.class);
        assertThatThrownBy(() -> chapters.changePublication(empty.getId(), PublicationMode.SCHEDULE,
                clock.instant().plusSeconds(60))).isInstanceOf(EmptyChapterException.class);
    }

    @Test
    void republishingKeepsTheOriginalDateAndUnpublishHidesIt() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 10);
        Instant first = chapters.changePublication(chapter.getId(), PublicationMode.NOW, null).getPublishAt();

        clock.advance(Duration.ofDays(1));
        assertThat(chapters.changePublication(chapter.getId(), PublicationMode.NOW, null).getPublishAt())
                .isEqualTo(first);

        chapters.changePublication(chapter.getId(), PublicationMode.DRAFT, null);
        assertThat(read.index()).isEmpty();
    }

    @Test
    void staleVersionCannotOverwriteNewerText() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 10);
        chapters.update(chapter.getId(), 1, new ChapterDraft("Nuevo", "cap-1", TEXT, 20));

        assertThatThrownBy(() -> chapters.update(chapter.getId(), 1, new ChapterDraft("Viejo", "cap-1", TEXT, 5)))
                .isInstanceOf(ChapterVersionConflictException.class);
        assertThat(chapters.get(chapter.getId()).getTitle()).isEqualTo("Nuevo");
        assertThat(chapters.get(chapter.getId()).getVersion()).isEqualTo(2);
    }

    @Test
    void publishedChapterCannotBeEmptied() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 10);
        chapters.changePublication(chapter.getId(), PublicationMode.NOW, null);

        assertThatThrownBy(() -> chapters.update(chapter.getId(), 1, new ChapterDraft("T", "cap-1", TEXT, 0)))
                .isInstanceOf(EmptyChapterException.class);
    }

    @Test
    void savingTextNeverOverwritesPublicationOrPosition() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 10);
        Instant at = clock.instant().plus(Duration.ofDays(2));
        // Mientras se guarda el texto, otra pestaña programa el capitulo y otra lo mueve.
        store.beforeWrite = () -> {
            chapters.changePublication(chapter.getId(), PublicationMode.SCHEDULE, at);
            Chapter moved = store.chapterRepository.findById(chapter.getId()).orElseThrow();
            moved.moveTo(7, clock.instant());
            store.chapterRepository.savePositions(List.of(moved));
        };

        Chapter saved = chapters.update(chapter.getId(), 1, new ChapterDraft("Nuevo", "cap-1", TEXT, 20));

        assertThat(saved.getTitle()).isEqualTo("Nuevo");
        assertThat(saved.getVersion()).isEqualTo(2);
        assertThat(saved.getPublishAt()).isEqualTo(at);
        assertThat(saved.getPosition()).isEqualTo(7);
    }

    @Test
    void textSavedMeanwhileIsNotLost() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 10);
        store.beforeWrite = () -> chapters.update(chapter.getId(), 1,
                new ChapterDraft("Otra pestaña", "cap-1", TEXT, 30));

        assertThatThrownBy(() -> chapters.update(chapter.getId(), 1, new ChapterDraft("Esta", "cap-1", TEXT, 20)))
                .isInstanceOf(ChapterVersionConflictException.class);
        assertThat(chapters.get(chapter.getId()).getTitle()).isEqualTo("Otra pestaña");
        assertThat(chapters.get(chapter.getId()).getVersion()).isEqualTo(2);
    }

    @Test
    void emptyingTextWhilePublishedMeanwhileIsRejected() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 10);
        store.beforeWrite = () -> chapters.changePublication(chapter.getId(), PublicationMode.NOW, null);

        assertThatThrownBy(() -> chapters.update(chapter.getId(), 1, new ChapterDraft("T", "cap-1", TEXT, 0)))
                .isInstanceOf(EmptyChapterException.class);
        assertThat(chapters.get(chapter.getId()).getWordCount()).isEqualTo(10);
    }

    @Test
    void changingPublicationNeverOverwritesText() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 10);
        // Mientras se publica, otra pestaña guarda un texto nuevo.
        store.beforeWrite = () -> chapters.update(chapter.getId(), 1, new ChapterDraft("Nuevo", "cap-1", TEXT, 20));

        Chapter published = chapters.changePublication(chapter.getId(), PublicationMode.NOW, null);

        assertThat(published.statusAt(clock.instant())).isEqualTo(ChapterStatus.PUBLISHED);
        assertThat(published.getTitle()).isEqualTo("Nuevo");
        assertThat(published.getWordCount()).isEqualTo(20);
        assertThat(published.getVersion()).isEqualTo(2);
    }

    @Test
    void publicationChangedMeanwhileIsDecidedAgainWithTheCurrentState() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 10);
        Instant at = clock.instant().plus(Duration.ofDays(2));
        store.beforeWrite = () -> chapters.changePublication(chapter.getId(), PublicationMode.SCHEDULE, at);

        Chapter draft = chapters.changePublication(chapter.getId(), PublicationMode.DRAFT, null);

        assertThat(draft.getPublishAt()).isNull();
    }

    @Test
    void slugsAreUniquePerBookAndValidated() {
        Book one = book("libro-1");
        Book two = book("libro-2");
        chapter(one, "cap-1", 1);

        assertThatThrownBy(() -> chapter(one, "cap-1", 1)).isInstanceOf(SlugInUseException.class);
        assertThat(chapter(two, "cap-1", 1)).isNotNull();
        assertThatThrownBy(() -> book("libro-1")).isInstanceOf(SlugInUseException.class);
        assertThatThrownBy(() -> new BookDraft(BookKind.BOOK, "x", "Con Espacios", null))
                .isInstanceOf(InvalidStoryException.class);
    }

    @Test
    void readingSequenceCrossesBooksAndSkipsUnpublished() {
        // Creados en desorden: el prologo se lee primero igual.
        Book first = book("libro-1");
        Book prologue = book(saga, BookKind.PROLOGUE, "prologo");
        Chapter p1 = chapter(prologue, "inicio", 10);
        Chapter draft = chapter(prologue, "borrador", 10);
        Chapter b1 = chapter(first, "cap-1", 10);
        chapters.changePublication(p1.getId(), PublicationMode.NOW, null);
        chapters.changePublication(b1.getId(), PublicationMode.NOW, null);

        var reading = read.chapter("saga", "prologo", "inicio");
        assertThat(reading.previous()).isNull();
        assertThat(reading.next().bookSlug()).isEqualTo("libro-1");
        assertThat(reading.next().slug()).isEqualTo("cap-1");
        assertThat(read.chapter("saga", "libro-1", "cap-1").previous().slug()).isEqualTo("inicio");
        assertThat(draft.getPublishAt()).isNull();
    }

    @Test
    void reorderRequiresEveryChapterOnce() {
        Book book = book("libro-1");
        Chapter a = chapter(book, "a", 1);
        Chapter b = chapter(book, "b", 1);

        assertThat(chapters.reorder(book.getId(), List.of(b.getId(), a.getId())))
                .extracting(s -> s.slug()).containsExactly("b", "a");
        assertThatThrownBy(() -> chapters.reorder(book.getId(), List.of(a.getId())))
                .isInstanceOf(StoryOrderMismatchException.class);
        assertThatThrownBy(() -> chapters.reorder(book.getId(), List.of(a.getId(), a.getId())))
                .isInstanceOf(StoryOrderMismatchException.class);
    }

    @Test
    void onlyEmptyBooksCanBeDeleted() {
        Book book = book("libro-1");
        Chapter chapter = chapter(book, "cap-1", 1);

        assertThatThrownBy(() -> books.delete(book.getId())).isInstanceOf(BookNotEmptyException.class);
        chapters.delete(chapter.getId());
        books.delete(book.getId());
        assertThat(store.books).isEmpty();
    }

    @Test
    void eachStoryHasOneProloguePerStoryAndItsOwnSlugs() {
        Story other = stories.create(new StoryDraft("Otra saga", "otra", null));
        book(saga, BookKind.PROLOGUE, "prologo");
        book(saga, BookKind.EPILOGUE, "epilogo");

        assertThatThrownBy(() -> book(saga, BookKind.PROLOGUE, "otro-prologo"))
                .isInstanceOf(DuplicateBookKindException.class);
        assertThatThrownBy(() -> book(saga, BookKind.EPILOGUE, "otro-epilogo"))
                .isInstanceOf(DuplicateBookKindException.class);
        // Mismo slug y otro prologo, pero en otro relato: permitido.
        assertThat(book(other, BookKind.PROLOGUE, "prologo")).isNotNull();
        assertThatThrownBy(() -> stories.create(new StoryDraft("x", "saga", null)))
                .isInstanceOf(SlugInUseException.class);
    }

    @Test
    void storiesShowOnlyWhenTheyHavePublishedChaptersAndKeepReadingInside() {
        Story other = stories.create(new StoryDraft("Otra saga", "otra", null));
        Chapter a = chapter(book(saga, BookKind.EPILOGUE, "fin"), "a", 10);
        Chapter b = chapter(book(other, BookKind.BOOK, "uno"), "b", 10);
        chapter(book("libro-1"), "borrador", 10);
        chapters.changePublication(a.getId(), PublicationMode.NOW, null);

        assertThat(read.index()).extracting(s -> s.story().getSlug()).containsExactly("saga");
        assertThat(read.story("saga").books()).extracting(bw -> bw.book().getSlug()).containsExactly("fin");
        assertThatThrownBy(() -> read.story("otra")).isInstanceOf(StoryNotFoundException.class);

        chapters.changePublication(b.getId(), PublicationMode.NOW, null);
        // Cada relato es su propia secuencia: no salta al otro.
        assertThat(read.chapter("saga", "fin", "a").next()).isNull();
        assertThat(read.chapter("otra", "uno", "b").previous()).isNull();
        assertThatThrownBy(() -> read.chapter("otra", "fin", "a")).isInstanceOf(ChapterNotFoundException.class);
    }

    @Test
    void onlyEmptyStoriesCanBeDeleted() {
        Book book = book("libro-1");
        assertThatThrownBy(() -> stories.delete(saga.getId())).isInstanceOf(StoryNotEmptyException.class);
        books.delete(book.getId());
        stories.delete(saga.getId());
        assertThat(store.stories).isEmpty();
    }
}

package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookDraft;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterDraft;
import co.com.canalavuuna.model.story.ChapterRelease;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryDraft;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.usecase.discord.DiscordFakes;
import co.com.canalavuuna.usecase.story.ManageChaptersUseCase.PublicationMode;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnnounceReleasedChaptersUseCaseTest {

    private static final String TEXT = "{\"type\":\"doc\"}";
    private final StepClock clock = new StepClock(Instant.parse("2026-12-10T10:00:00Z"));
    private final InMemoryStories store = new InMemoryStories();
    private final DiscordFakes.Client discord = new DiscordFakes.Client();
    private final DiscordFakes.Channels channels = new DiscordFakes.Channels();
    private final ManageStoriesUseCase stories = new ManageStoriesUseCase(store.storyRepository,
            store.bookRepository, UUID::randomUUID, clock);
    private final ManageBooksUseCase books = new ManageBooksUseCase(store.storyRepository, store.bookRepository,
            store.chapterRepository, UUID::randomUUID, clock);
    private final ManageChaptersUseCase chapters = new ManageChaptersUseCase(store.bookRepository,
            store.chapterRepository, UUID::randomUUID, clock);
    private final AnnounceReleasedChaptersUseCase announce = new AnnounceReleasedChaptersUseCase(
            store.chapterRepository, store.bookRepository, store.storyRepository, channels, discord, clock);
    private final Story saga = stories.create(new StoryDraft("El Legado de la Luz", "saga", null));
    private final Book book = books.create(saga.getId(), new BookDraft(BookKind.BOOK, "Libro uno", "libro-1", null));

    {
        channels.current = DiscordFakes.channel("111", "222", clock.instant());
    }

    private Chapter chapter(String slug) {
        return chapters.create(book.getId(), new ChapterDraft("Capitulo " + slug, slug, TEXT, 100));
    }

    private Chapter schedule(String slug, Duration in) {
        Chapter chapter = chapter(slug);
        chapters.changePublication(chapter.getId(), PublicationMode.SCHEDULE, clock.instant().plus(in));
        return chapter;
    }

    @Test
    void scheduledChapterIsAnnouncedOnceWhenItsTimeComes() {
        schedule("cap-1", Duration.ofHours(2));

        assertThat(announce.execute()).isZero();
        assertThat(discord.announced).isEmpty();

        clock.advance(Duration.ofHours(2));
        assertThat(announce.execute()).isEqualTo(1);
        assertThat(announce.execute()).isZero();

        assertThat(discord.announced).singleElement().satisfies(r -> {
            assertThat(r.storyTitle()).isEqualTo("El Legado de la Luz");
            assertThat(r.storySlug()).isEqualTo("saga");
            assertThat(r.bookTitle()).isEqualTo("Libro uno");
            assertThat(r.bookSlug()).isEqualTo("libro-1");
            assertThat(r.chapterTitle()).isEqualTo("Capitulo cap-1");
            assertThat(r.chapterSlug()).isEqualTo("cap-1");
            assertThat(r.publishAt()).isEqualTo(clock.instant());
        });
    }

    @Test
    void draftsAreNeverAnnouncedAndPublishNowIsAnnounced() {
        chapter("borrador");
        Chapter now = chapter("ya");
        chapters.changePublication(now.getId(), PublicationMode.NOW, null);

        announce.execute();

        assertThat(discord.announced).extracting(ChapterRelease::chapterSlug).containsExactly("ya");
    }

    @Test
    void failedAnnouncementIsRetriedOnTheNextRunInOrder() {
        schedule("cap-1", Duration.ofMinutes(1));
        schedule("cap-2", Duration.ofMinutes(2));
        clock.advance(Duration.ofMinutes(5));
        discord.failNext = true;

        assertThatThrownBy(announce::execute).isInstanceOf(DiscordRequestFailedException.class);
        assertThat(discord.announced).isEmpty();
        assertThat(channels.current.lastError()).isEqualTo("HTTP 500: boom");
        assertThat(channels.current.lastErrorAt()).isEqualTo(clock.instant());

        assertThat(announce.execute()).isEqualTo(2);
        assertThat(discord.announced).extracting(ChapterRelease::chapterSlug).containsExactly("cap-1", "cap-2");
        assertThat(channels.current.lastError()).isNull();
    }

    @Test
    void sendsAtMostOneBatchPerRun() {
        for (int i = 0; i < AnnounceReleasedChaptersUseCase.BATCH + 2; i++) {
            schedule("cap-" + i, Duration.ofMinutes(i + 1L));
        }
        clock.advance(Duration.ofHours(1));

        assertThat(announce.execute()).isEqualTo(AnnounceReleasedChaptersUseCase.BATCH);
        assertThat(announce.execute()).isEqualTo(2);
        assertThat(discord.announced).extracting(ChapterRelease::chapterSlug).startsWith("cap-0", "cap-1");
    }

    @Test
    void republishingAnAnnouncedChapterDoesNotAnnounceItAgain() {
        Chapter chapter = chapter("cap-1");
        chapters.changePublication(chapter.getId(), PublicationMode.NOW, null);
        announce.execute();

        clock.advance(Duration.ofMinutes(1));
        chapters.changePublication(chapter.getId(), PublicationMode.DRAFT, null);
        chapters.changePublication(chapter.getId(), PublicationMode.NOW, null);
        announce.execute();

        assertThat(discord.announced).hasSize(1);
    }

    @Test
    void withoutChannelNothingIsMarkedSoItIsAnnouncedOnceConnected() {
        schedule("cap-1", Duration.ofMinutes(1));
        clock.advance(Duration.ofMinutes(2));
        channels.current = null;

        assertThat(announce.execute()).isZero();
        assertThat(store.announced).isEmpty();

        channels.current = DiscordFakes.channel("111", "222", clock.instant());
        assertThat(announce.execute()).isEqualTo(1);
    }

    @Test
    void oldChaptersAreMarkedWithoutAnnouncingThemAndDoNotTakeBatchSlots() {
        for (int i = 0; i < AnnounceReleasedChaptersUseCase.BATCH + 3; i++) {
            schedule("viejo-" + i, Duration.ofMinutes(i + 1L));
        }
        clock.advance(AnnounceReleasedChaptersUseCase.STALE_AFTER.plus(Duration.ofHours(1)));
        Chapter recent = chapter("nuevo");
        chapters.changePublication(recent.getId(), PublicationMode.NOW, null);

        assertThat(announce.execute()).isEqualTo(1);

        assertThat(discord.announced).extracting(ChapterRelease::chapterSlug).containsExactly("nuevo");
        assertThat(store.announced).hasSize(AnnounceReleasedChaptersUseCase.BATCH + 4);
    }
}

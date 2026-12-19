package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookDraft;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterDraft;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryDraft;
import co.com.canalavuuna.model.discord.DiscordPurpose;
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
    private final DiscordFakes.Setup setup = new DiscordFakes.Setup(clock);
    private final DiscordFakes.Client discord = setup.client;
    private final DiscordFakes.Channels channels = setup.channels;
    private final ManageStoriesUseCase stories = new ManageStoriesUseCase(store.storyRepository,
            store.bookRepository, UUID::randomUUID, clock);
    private final ManageBooksUseCase books = new ManageBooksUseCase(store.storyRepository, store.bookRepository,
            store.chapterRepository, UUID::randomUUID, clock);
    private final ManageChaptersUseCase chapters = new ManageChaptersUseCase(store.bookRepository,
            store.chapterRepository, UUID::randomUUID, clock);
    private final AnnounceReleasedChaptersUseCase announce = new AnnounceReleasedChaptersUseCase(
            store.chapterRepository, store.bookRepository, store.storyRepository,
            (story, book, chapter) -> "https://front.test/share/" + story + "/" + book + "/" + chapter,
            setup.delivery, clock);
    private final Story saga = stories.create(new StoryDraft("El Legado de la Luz", "saga", null));
    private final Book book = books.create(saga.getId(), new BookDraft(BookKind.BOOK, "Libro uno", "libro-1", null));

    {
        setup.connect(DiscordPurpose.CHAPTERS, clock.instant());
    }

    private static String link(String chapterSlug) {
        return "https://front.test/share/saga/libro-1/" + chapterSlug;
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
        assertThat(discord.sent).isEmpty();

        clock.advance(Duration.ofHours(2));
        assertThat(announce.execute()).isEqualTo(1);
        assertThat(announce.execute()).isZero();

        assertThat(discord.sent).singleElement().satisfies(sent -> {
            assertThat(sent.purpose()).isEqualTo(DiscordPurpose.CHAPTERS);
            assertThat(sent.notifies()).isTrue();
            assertThat(sent.message().content()).isEqualTo("📖 Nuevo capítulo de **El Legado de la Luz** · Libro uno\n"
                    + "## Capitulo cap\\-1\n" + link("cap-1"));
        });
    }

    @Test
    void draftsAreNeverAnnouncedAndPublishNowIsAnnounced() {
        chapter("borrador");
        Chapter now = chapter("ya");
        chapters.changePublication(now.getId(), PublicationMode.NOW, null);

        announce.execute();

        assertThat(discord.links()).containsExactly(link("ya"));
    }

    @Test
    void failedAnnouncementIsRetriedOnTheNextRunInOrder() {
        schedule("cap-1", Duration.ofMinutes(1));
        schedule("cap-2", Duration.ofMinutes(2));
        clock.advance(Duration.ofMinutes(5));
        discord.failNext = true;

        assertThatThrownBy(announce::execute).isInstanceOf(DiscordRequestFailedException.class);
        assertThat(discord.sent).isEmpty();
        assertThat(channels.get(DiscordPurpose.CHAPTERS).lastError()).isEqualTo("HTTP 500: boom");
        assertThat(channels.get(DiscordPurpose.CHAPTERS).lastErrorAt()).isEqualTo(clock.instant());

        assertThat(announce.execute()).isEqualTo(1);
        assertThat(discord.links()).containsExactly(link("cap-1"));
        assertThat(discord.sent.getFirst().message().content()).contains("Capitulo cap\\-1", "Capitulo cap\\-2");
        assertThat(store.announced).hasSize(2);
        assertThat(channels.get(DiscordPurpose.CHAPTERS).lastError()).isNull();
    }

    @Test
    void sendsAtMostOneBatchOfMessagesPerRun() {
        for (int i = 0; i < AnnounceReleasedChaptersUseCase.BATCH + 2; i++) {
            Book other = books.create(saga.getId(), new BookDraft(BookKind.BOOK, "Libro " + i, "libro-x" + i, null));
            Chapter chapter = chapters.create(other.getId(), new ChapterDraft("Capitulo", "cap", TEXT, 100));
            chapters.changePublication(chapter.getId(), PublicationMode.SCHEDULE,
                    clock.instant().plus(Duration.ofMinutes(i + 1L)));
        }
        clock.advance(Duration.ofHours(1));

        assertThat(announce.execute()).isEqualTo(AnnounceReleasedChaptersUseCase.BATCH);
        assertThat(store.announced).hasSize(AnnounceReleasedChaptersUseCase.BATCH);
        assertThat(announce.execute()).isEqualTo(2);
        assertThat(discord.links()).startsWith("https://front.test/share/saga/libro-x0/cap",
                "https://front.test/share/saga/libro-x1/cap");
    }

    @Test
    void chaptersOfTheSameBookReleasedTogetherGoInOneMessageInReadingOrder() {
        Instant at = clock.instant().plus(Duration.ofDays(1));
        for (String slug : new String[]{"uno", "dos", "tres"}) {
            chapters.changePublication(chapter(slug).getId(), PublicationMode.SCHEDULE, at);
        }
        clock.advance(Duration.ofDays(1));

        assertThat(announce.execute()).isEqualTo(1);
        assertThat(announce.execute()).isZero();

        assertThat(discord.sent).singleElement().satisfies(sent -> assertThat(sent.message().content())
                .isEqualTo("📖 3 capítulos nuevos de **El Legado de la Luz** · Libro uno\n"
                        + "- Capitulo uno\n- Capitulo dos\n- Capitulo tres\n" + link("uno")));
        assertThat(store.announced).hasSize(3);
    }

    @Test
    void eachBookGetsItsOwnMessageAndALoneChapterKeepsItsTemplate() {
        Book second = books.create(saga.getId(), new BookDraft(BookKind.BOOK, "Libro dos", "libro-2", null));
        Instant at = clock.instant().plus(Duration.ofHours(1));
        chapters.changePublication(chapter("a").getId(), PublicationMode.SCHEDULE, at);
        chapters.changePublication(chapter("b").getId(), PublicationMode.SCHEDULE, at);
        Chapter alone = chapters.create(second.getId(), new ChapterDraft("Solo", "solo", TEXT, 100));
        chapters.changePublication(alone.getId(), PublicationMode.SCHEDULE, at);
        clock.advance(Duration.ofHours(1));

        assertThat(announce.execute()).isEqualTo(2);

        assertThat(discord.sent).extracting(sent -> sent.message().content()).containsExactly(
                "📖 2 capítulos nuevos de **El Legado de la Luz** · Libro uno\n- Capitulo a\n- Capitulo b\n"
                        + link("a"),
                "📖 Nuevo capítulo de **El Legado de la Luz** · Libro dos\n## Solo\n"
                        + "https://front.test/share/saga/libro-2/solo");
    }

    @Test
    void booksReleasedAtTheSameTimeAreAnnouncedInReadingOrder() {
        Book second = books.create(saga.getId(), new BookDraft(BookKind.BOOK, "Libro dos", "libro-2", null));
        Book prologue = books.create(saga.getId(), new BookDraft(BookKind.PROLOGUE, "Prólogo", "prologo", null));
        Instant at = clock.instant().plus(Duration.ofHours(1));
        for (Book target : new Book[]{second, prologue, book}) {
            Chapter chapter = chapters.create(target.getId(), new ChapterDraft("Cap", "cap", TEXT, 100));
            chapters.changePublication(chapter.getId(), PublicationMode.SCHEDULE, at);
        }
        clock.advance(Duration.ofHours(1));

        assertThat(announce.execute()).isEqualTo(3);

        assertThat(discord.links()).containsExactly("https://front.test/share/saga/prologo/cap", link("cap"),
                "https://front.test/share/saga/libro-2/cap");
    }

    @Test
    void aBatchUsesItsOwnTemplateAndMention() {
        setup.templates.save(new co.com.canalavuuna.model.discord.MessageTemplate(
                co.com.canalavuuna.model.discord.MessageKind.CHAPTER_BATCH, "¡{cantidad}! {capitulos} {enlace}",
                co.com.canalavuuna.model.discord.Mention.HERE, null));
        Instant at = clock.instant().plus(Duration.ofMinutes(5));
        chapters.changePublication(chapter("a").getId(), PublicationMode.SCHEDULE, at);
        chapters.changePublication(chapter("b").getId(), PublicationMode.SCHEDULE, at);
        clock.advance(Duration.ofMinutes(5));

        announce.execute();

        assertThat(discord.sent).singleElement().satisfies(sent -> assertThat(sent.message().content())
                .isEqualTo("@here ¡2! Capitulo a " + link("a") + "\n¡2! Capitulo b " + link("a")));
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

        assertThat(discord.sent).hasSize(1);
    }

    @Test
    void withoutChannelNothingIsMarkedSoItIsAnnouncedOnceConnected() {
        schedule("cap-1", Duration.ofMinutes(1));
        clock.advance(Duration.ofMinutes(2));
        channels.delete(DiscordPurpose.CHAPTERS);
        setup.connect(DiscordPurpose.YOUTUBE, clock.instant());

        assertThat(announce.execute()).isZero();
        assertThat(store.announced).isEmpty();

        setup.connect(DiscordPurpose.CHAPTERS, clock.instant());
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

        assertThat(discord.links()).containsExactly(link("nuevo"));
        assertThat(store.announced).hasSize(AnnounceReleasedChaptersUseCase.BATCH + 4);
    }

    @Test
    void usesTheTemplateEditedInThePanelWithItsMention() {
        setup.templates.save(new co.com.canalavuuna.model.discord.MessageTemplate(
                co.com.canalavuuna.model.discord.MessageKind.CHAPTER, "Nuevo: {capitulo} {enlace}",
                co.com.canalavuuna.model.discord.Mention.EVERYONE, null));
        chapters.changePublication(chapter("cap-1").getId(), PublicationMode.NOW, null);

        announce.execute();

        assertThat(discord.sent).singleElement().satisfies(sent -> {
            assertThat(sent.message().content()).isEqualTo("@everyone Nuevo: Capitulo cap\\-1 " + link("cap-1"));
            assertThat(sent.message().mention()).isEqualTo(co.com.canalavuuna.model.discord.Mention.EVERYONE);
        });
    }
}

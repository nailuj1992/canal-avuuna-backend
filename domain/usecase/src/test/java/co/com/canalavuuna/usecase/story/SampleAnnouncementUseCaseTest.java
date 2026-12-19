package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.shared.PageResult;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookDraft;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterDraft;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryDraft;
import co.com.canalavuuna.model.discord.DiscordCard;
import co.com.canalavuuna.model.twitch.TwitchStream;
import co.com.canalavuuna.model.twitch.TwitchSubscription;
import co.com.canalavuuna.model.twitch.TwitchUser;
import co.com.canalavuuna.model.twitch.gateways.TwitchClient;
import co.com.canalavuuna.model.twitch.gateways.TwitchSubscriptionRepository;
import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.VideoKind;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;
import co.com.canalavuuna.usecase.discord.SampleAnnouncementUseCase;
import co.com.canalavuuna.usecase.discord.Stubs;
import co.com.canalavuuna.usecase.story.ManageChaptersUseCase.PublicationMode;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** El mensaje de prueba usa contenido real cuando lo hay. */
class SampleAnnouncementUseCaseTest {

    private static final String TEXT = "{\"type\":\"doc\"}";
    private final StepClock clock = new StepClock(Instant.parse("2026-12-10T10:00:00Z"));
    private final InMemoryStories store = new InMemoryStories();
    private final List<Video> catalog = new ArrayList<>();
    private TwitchSubscription subscription;
    private TwitchStream stream;
    private final ManageStoriesUseCase stories = new ManageStoriesUseCase(store.storyRepository,
            store.bookRepository, UUID::randomUUID, clock);
    private final ManageBooksUseCase books = new ManageBooksUseCase(store.storyRepository, store.bookRepository,
            store.chapterRepository, UUID::randomUUID, clock);
    private final ManageChaptersUseCase chapters = new ManageChaptersUseCase(store.bookRepository,
            store.chapterRepository, UUID::randomUUID, clock);
    private final SampleAnnouncementUseCase samples = new SampleAnnouncementUseCase(store.chapterRepository,
            store.bookRepository, store.storyRepository,
            (story, book, chapter) -> "https://front.test/share/" + story + "/" + book + "/" + chapter,
            Stubs.stub(VideoCatalogRepository.class, Map.of("findVideos", args -> {
                VideoKind kind = (VideoKind) args[0];
                List<Video> items = catalog.stream().filter(v -> v.isShort() == (kind == VideoKind.SHORT))
                        .limit(1).toList();
                return new PageResult<>(items, 0, 1, items.size());
            })),
            Stubs.stub(TwitchSubscriptionRepository.class, Map.of("find", args -> Optional.ofNullable(subscription))),
            Stubs.stub(TwitchClient.class, Map.of("isConfigured", args -> true,
                    "findUser", args -> Optional.of(new TwitchUser("42", "nailuj_", "Nailuj_",
                            "https://static-cdn.jtvnw.net/jtv_user_pictures/avatar.png")),
                    "currentStream", args -> Optional.ofNullable(stream))),
            clock);

    @Test
    void withoutContentItUsesTheSampleData() {
        for (MessageKind kind : MessageKind.values()) {
            assertThat(samples.variables(kind)).isEqualTo(kind.sample());
        }
    }

    @Test
    void chapterTestLinksToTheLatestPublishedChapter() {
        Story saga = stories.create(new StoryDraft("El Legado de la Luz", "saga", null));
        Book book = books.create(saga.getId(), new BookDraft(BookKind.BOOK, "Libro uno", "libro-1", null));
        Chapter first = chapters.create(book.getId(), new ChapterDraft("Primero", "primero", TEXT, 100));
        chapters.changePublication(first.getId(), PublicationMode.NOW, null);
        clock.advance(Duration.ofHours(1));
        Chapter second = chapters.create(book.getId(), new ChapterDraft("Segundo", "segundo", TEXT, 100));
        chapters.changePublication(second.getId(), PublicationMode.NOW, null);
        Chapter scheduled = chapters.create(book.getId(), new ChapterDraft("Futuro", "futuro", TEXT, 100));
        chapters.changePublication(scheduled.getId(), PublicationMode.SCHEDULE, clock.instant().plus(Duration.ofDays(1)));
        chapters.create(book.getId(), new ChapterDraft("Borrador", "borrador", TEXT, 100));

        assertThat(samples.variables(MessageKind.CHAPTER)).isEqualTo(Map.of("relato", "El Legado de la Luz",
                "libro", "Libro uno", "capitulo", "Segundo", "enlace", "https://front.test/share/saga/libro-1/segundo"));
    }

    @Test
    void batchTestListsTheLastPublishedChaptersOfThatBook() {
        Story saga = stories.create(new StoryDraft("El Legado de la Luz", "saga", null));
        Book book = books.create(saga.getId(), new BookDraft(BookKind.BOOK, "Libro uno", "libro-1", null));
        for (String title : new String[]{"Uno", "Dos", "Tres", "Cuatro"}) {
            Chapter chapter = chapters.create(book.getId(), new ChapterDraft(title, title.toLowerCase(), TEXT, 100));
            chapters.changePublication(chapter.getId(), PublicationMode.NOW, null);
            clock.advance(Duration.ofMinutes(1));
        }
        chapters.create(book.getId(), new ChapterDraft("Borrador", "borrador", TEXT, 100));

        assertThat(samples.variables(MessageKind.CHAPTER_BATCH)).isEqualTo(Map.of("relato", "El Legado de la Luz",
                "libro", "Libro uno", "cantidad", "3", "capitulos", "Dos\nTres\nCuatro",
                "enlace", "https://front.test/share/saga/libro-1/dos"));
    }

    @Test
    void batchTestWithASingleChapterUsesTheSampleData() {
        Story saga = stories.create(new StoryDraft("El Legado de la Luz", "saga", null));
        Book book = books.create(saga.getId(), new BookDraft(BookKind.BOOK, "Libro uno", "libro-1", null));
        Chapter only = chapters.create(book.getId(), new ChapterDraft("Uno", "uno", TEXT, 100));
        chapters.changePublication(only.getId(), PublicationMode.NOW, null);

        assertThat(samples.variables(MessageKind.CHAPTER_BATCH)).isEqualTo(MessageKind.CHAPTER_BATCH.sample());
    }

    @Test
    void youtubeTestsLinkToTheLatestVideoOrShort() {
        catalog.add(new Video("vid12345678", "Mi video", clock.instant(), 600, null, null, false, true));
        catalog.add(new Video("sho12345678", "Mi short", clock.instant(), 30, null, null, true, true));

        assertThat(samples.variables(MessageKind.VIDEO))
                .isEqualTo(Map.of("titulo", "Mi video", "enlace", "https://youtu.be/vid12345678"));
        assertThat(samples.variables(MessageKind.PREMIERE)).containsEntry("enlace", "https://youtu.be/vid12345678");
        assertThat(samples.variables(MessageKind.SHORT))
                .isEqualTo(Map.of("titulo", "Mi short", "enlace", "https://www.youtube.com/shorts/sho12345678"));
    }

    @Test
    void liveTestLinksToTheConnectedTwitchChannel() {
        subscription = new TwitchSubscription("42", "nailuj_", "Nailuj_", "sub", "secret", "enabled", null, null,
                clock.instant(), clock.instant());

        assertThat(samples.variables(MessageKind.LIVE)).containsEntry("canal", "Nailuj_")
                .containsEntry("enlace", "https://www.twitch.tv/nailuj_")
                .containsEntry("titulo", MessageKind.LIVE.sample().get("titulo"));
        DiscordCard card = samples.announcement(MessageKind.LIVE).card().orElseThrow();
        assertThat(card.authorName()).isEqualTo("Nailuj_ está en directo en Twitch");
        assertThat(card.authorIconUrl()).isEqualTo("https://static-cdn.jtvnw.net/jtv_user_pictures/avatar.png");
        assertThat(card.url()).isEqualTo("https://www.twitch.tv/nailuj_");
        assertThat(card.imageUrl()).isNull();

        stream = new TwitchStream("st", "Conociendo Praga", "IRL", 12L, "https://static-cdn.jtvnw.net/p.jpg",
                clock.instant());
        card = samples.announcement(MessageKind.LIVE).card().orElseThrow();
        assertThat(card.title()).isEqualTo("Conociendo Praga");
        assertThat(card.imageUrl()).isEqualTo("https://static-cdn.jtvnw.net/p.jpg");
        assertThat(card.fields()).extracting(DiscordCard.Field::value).containsExactly("IRL", "12");
    }

    @Test
    void liveSampleHasACardEvenWithoutAChannel() {
        assertThat(samples.announcement(MessageKind.LIVE).card()).isPresent();
        assertThat(samples.announcement(MessageKind.VIDEO).card()).isEmpty();
    }
}

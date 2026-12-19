package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.Announcement;
import co.com.canalavuuna.model.discord.DiscordCard;
import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.site.gateways.SiteLinks;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.ChapterBatchRelease;
import co.com.canalavuuna.model.story.ChapterRelease;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;
import co.com.canalavuuna.model.twitch.TwitchLive;
import co.com.canalavuuna.model.twitch.TwitchStream;
import co.com.canalavuuna.model.twitch.TwitchSubscription;
import co.com.canalavuuna.model.twitch.TwitchUser;
import co.com.canalavuuna.model.twitch.gateways.TwitchClient;
import co.com.canalavuuna.model.twitch.gateways.TwitchSubscriptionRepository;
import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.VideoKind;
import co.com.canalavuuna.model.youtube.VideoRelease;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Datos del mensaje de prueba: contenido real cuando lo hay (el ultimo capitulo publicado, el ultimo video o Short del
 * catalogo, el canal de Twitch conectado con su foto y, si esta en directo, su directo), para que la prueba se vea como
 * un anuncio de verdad, con su vista previa y su tarjeta. Si no hay nada, los datos de ejemplo de
 * {@link MessageKind#sample()}.
 */
public class SampleAnnouncementUseCase {

    /** Capitulos del mensaje de prueba de varios a la vez. */
    private static final int SAMPLE_BATCH = 3;

    private final ChapterRepository chapters;
    private final BookRepository books;
    private final StoryRepository stories;
    private final SiteLinks links;
    private final VideoCatalogRepository videos;
    private final TwitchSubscriptionRepository twitch;
    private final TwitchClient twitchClient;
    private final Clock clock;

    public SampleAnnouncementUseCase(ChapterRepository chapters, BookRepository books, StoryRepository stories,
                                     SiteLinks links, VideoCatalogRepository videos,
                                     TwitchSubscriptionRepository twitch, TwitchClient twitchClient, Clock clock) {
        this.chapters = chapters;
        this.books = books;
        this.stories = stories;
        this.links = links;
        this.videos = videos;
        this.twitch = twitch;
        this.twitchClient = twitchClient;
        this.clock = clock;
    }

    public Map<String, String> variables(MessageKind kind) {
        return announcement(kind).variables();
    }

    /** El anuncio de prueba: variables y, si el tipo la lleva, tarjeta. */
    public Announcement announcement(MessageKind kind) {
        Optional<Announcement> real = switch (kind) {
            case CHAPTER -> latestChapter().map(Announcement.class::cast);
            case CHAPTER_BATCH -> latestBatch().map(Announcement.class::cast);
            case VIDEO -> latestVideo(VideoKind.VIDEO, MessageKind.VIDEO).map(Announcement.class::cast);
            case SHORT -> latestVideo(VideoKind.SHORT, MessageKind.SHORT).map(Announcement.class::cast);
            case PREMIERE -> latestVideo(VideoKind.VIDEO, MessageKind.PREMIERE).map(Announcement.class::cast);
            case LIVE -> twitch.find().map(this::twitchLive);
        };
        return real.orElseGet(() -> sample(kind));
    }

    /** Datos de ejemplo; los directos, con una tarjeta de ejemplo. */
    private static Announcement sample(MessageKind kind) {
        Optional<DiscordCard> card = kind == MessageKind.LIVE ? sampleLive().card() : Optional.empty();
        return new Announcement() {
            @Override
            public MessageKind kind() {
                return kind;
            }

            @Override
            public Map<String, String> variables() {
                return kind.sample();
            }

            @Override
            public Optional<DiscordCard> card() {
                return card;
            }
        };
    }

    private static TwitchLive sampleLive() {
        Map<String, String> sample = MessageKind.LIVE.sample();
        return new TwitchLive("test", "twitch", sample.get("canal"), sample.get("titulo"), sample.get("juego"));
    }

    private Optional<ChapterRelease> latestChapter() {
        Instant now = clock.instant();
        return chapters.findAllSummaries().stream()
                .filter(c -> c.publishAt() != null && !c.publishAt().isAfter(now))
                .sorted(Comparator.comparing(ChapterSummary::publishAt).reversed())
                .map(this::release)
                .flatMap(Optional::stream)
                .findFirst();
    }

    /** Los ultimos capitulos publicados del libro del ultimo capitulo, en orden de lectura (si hay al menos dos). */
    private Optional<ChapterBatchRelease> latestBatch() {
        Instant now = clock.instant();
        List<ChapterSummary> released = chapters.findAllSummaries().stream()
                .filter(c -> c.publishAt() != null && !c.publishAt().isAfter(now)).toList();
        return released.stream().max(Comparator.comparing(ChapterSummary::publishAt)).flatMap(latest -> {
            List<ChapterSummary> book = released.stream().filter(c -> c.bookId().equals(latest.bookId()))
                    .sorted(Comparator.comparingInt(ChapterSummary::position)).toList();
            if (book.size() < 2) {
                return Optional.empty();
            }
            List<ChapterSummary> last = book.subList(Math.max(0, book.size() - SAMPLE_BATCH), book.size());
            return release(last.getFirst()).map(first -> new ChapterBatchRelease(first.storyTitle(),
                    first.bookTitle(), last.stream().map(ChapterSummary::title).toList(), first.url()));
        });
    }

    private Optional<ChapterRelease> release(ChapterSummary chapter) {
        Optional<Book> book = books.findById(chapter.bookId());
        Optional<Story> story = book.flatMap(b -> stories.findById(b.getStoryId()));
        if (book.isEmpty() || story.isEmpty()) {
            return Optional.empty();
        }
        String url = links.chapterShareUrl(story.get().getSlug(), book.get().getSlug(), chapter.slug());
        return Optional.of(new ChapterRelease(chapter.id(), story.get().getTitle(), book.get().getTitle(),
                chapter.title(), url, chapter.publishAt()));
    }

    private Optional<VideoRelease> latestVideo(VideoKind catalogKind, MessageKind kind) {
        return videos.findVideos(catalogKind, true, 0, 1).items().stream().findFirst()
                .map((Video v) -> new VideoRelease(v.id(), v.title(), kind));
    }

    /**
     * El canal real con su foto. Si esta en directo, los datos del directo; si no, titulo y categoria de ejemplo. Si
     * Twitch falla, sin foto ni directo.
     */
    private TwitchLive twitchLive(TwitchSubscription sub) {
        String avatar = quietly(() -> twitchClient.findUser(sub.login()).map(TwitchUser::profileImageUrl).orElse(null));
        TwitchStream stream = quietly(() -> twitchClient.currentStream(sub.broadcasterId()).orElse(null));
        if (stream == null) {
            Map<String, String> sample = MessageKind.LIVE.sample();
            stream = new TwitchStream("test", sample.get("titulo"), sample.get("juego"));
        }
        return TwitchLive.of("test", sub.login(), sub.displayName(), stream, avatar);
    }

    private <T> T quietly(Supplier<T> call) {
        if (!twitchClient.isConfigured()) {
            return null;
        }
        try {
            return call.get();
        } catch (RuntimeException e) {
            return null;
        }
    }
}

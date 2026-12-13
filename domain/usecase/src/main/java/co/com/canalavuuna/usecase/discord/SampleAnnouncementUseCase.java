package co.com.canalavuuna.usecase.discord;

import co.com.canalavuuna.model.discord.Announcement;
import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.site.gateways.SiteLinks;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.ChapterRelease;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;
import co.com.canalavuuna.model.twitch.TwitchLive;
import co.com.canalavuuna.model.twitch.gateways.TwitchSubscriptionRepository;
import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.VideoKind;
import co.com.canalavuuna.model.youtube.VideoRelease;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Datos del mensaje de prueba: contenido real cuando lo hay (el ultimo capitulo publicado, el ultimo video o Short del
 * catalogo, el canal de Twitch conectado), para que la prueba se vea como un anuncio de verdad, con su vista previa. Si
 * no hay nada, los datos de ejemplo de {@link MessageKind#sample()}.
 */
public class SampleAnnouncementUseCase {

    private final ChapterRepository chapters;
    private final BookRepository books;
    private final StoryRepository stories;
    private final SiteLinks links;
    private final VideoCatalogRepository videos;
    private final TwitchSubscriptionRepository twitch;
    private final Clock clock;

    public SampleAnnouncementUseCase(ChapterRepository chapters, BookRepository books, StoryRepository stories,
                                     SiteLinks links, VideoCatalogRepository videos,
                                     TwitchSubscriptionRepository twitch, Clock clock) {
        this.chapters = chapters;
        this.books = books;
        this.stories = stories;
        this.links = links;
        this.videos = videos;
        this.twitch = twitch;
        this.clock = clock;
    }

    public Map<String, String> variables(MessageKind kind) {
        Optional<Map<String, String>> real = switch (kind) {
            case CHAPTER -> latestChapter().map(Announcement::variables);
            case VIDEO -> latestVideo(VideoKind.VIDEO, MessageKind.VIDEO).map(Announcement::variables);
            case SHORT -> latestVideo(VideoKind.SHORT, MessageKind.SHORT).map(Announcement::variables);
            case PREMIERE -> latestVideo(VideoKind.VIDEO, MessageKind.PREMIERE).map(Announcement::variables);
            case LIVE -> twitchChannel(kind);
        };
        return real.orElseGet(kind::sample);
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

    /** El canal real; el titulo y la categoria, de ejemplo (puede que no haya directo en curso). */
    private Optional<Map<String, String>> twitchChannel(MessageKind kind) {
        return twitch.find().map(sub -> {
            Map<String, String> values = new HashMap<>(
                    new TwitchLive("test", sub.login(), sub.displayName(), null, null).variables());
            values.put("titulo", kind.sample().get("titulo"));
            values.put("juego", kind.sample().get("juego"));
            return values;
        });
    }
}

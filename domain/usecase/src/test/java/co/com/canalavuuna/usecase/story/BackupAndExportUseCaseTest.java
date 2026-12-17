package co.com.canalavuuna.usecase.story;

import co.com.canalavuuna.model.backup.BackupFile;
import co.com.canalavuuna.model.backup.SiteSnapshot;
import co.com.canalavuuna.model.backup.exceptions.BackupNotFoundException;
import co.com.canalavuuna.model.backup.exceptions.BackupStorageNotConfiguredException;
import co.com.canalavuuna.model.backup.gateways.BackupStorage;
import co.com.canalavuuna.model.image.StoryImage;
import co.com.canalavuuna.model.image.gateways.StoryImageRepository;
import co.com.canalavuuna.model.link.SocialLink;
import co.com.canalavuuna.model.link.gateways.SocialLinkRepository;
import co.com.canalavuuna.model.story.Book;
import co.com.canalavuuna.model.story.BookDraft;
import co.com.canalavuuna.model.story.BookKind;
import co.com.canalavuuna.model.story.ChapterDraft;
import co.com.canalavuuna.model.story.Story;
import co.com.canalavuuna.model.story.StoryDraft;
import co.com.canalavuuna.model.story.StoryExport;
import co.com.canalavuuna.model.story.exceptions.StoryNotFoundException;
import co.com.canalavuuna.model.twitch.gateways.TwitchClipRepository;
import co.com.canalavuuna.usecase.backup.BackupSiteUseCase;
import co.com.canalavuuna.usecase.discord.Stubs;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BackupAndExportUseCaseTest {

    private static final String TEXT = "{\"type\":\"doc\",\"content\":[]}";

    private final StepClock clock = new StepClock(Instant.parse("2026-12-10T10:00:00Z"));
    private final InMemoryStories store = new InMemoryStories();
    private final ManageStoriesUseCase stories = new ManageStoriesUseCase(store.storyRepository,
            store.bookRepository, UUID::randomUUID, clock);
    private final ManageBooksUseCase books = new ManageBooksUseCase(store.storyRepository, store.bookRepository,
            store.chapterRepository, UUID::randomUUID, clock);
    private final ManageChaptersUseCase chapters = new ManageChaptersUseCase(store.bookRepository,
            store.chapterRepository, UUID::randomUUID, clock);
    private final ExportStoryUseCase export = new ExportStoryUseCase(store.storyRepository, store.bookRepository,
            store.chapterRepository);
    private final FakeBackups storage = new FakeBackups(true);
    private final List<SiteSnapshot> encoded = new ArrayList<>();

    private BackupSiteUseCase backups(FakeBackups s) {
        return new BackupSiteUseCase(new NoLinks(), store.storyRepository, store.bookRepository,
                store.chapterRepository, new NoImages(),
                Stubs.stub(TwitchClipRepository.class, Map.of(
                        "hiddenIds", args -> List.of("HiddenClip"))), snapshot -> {
                    encoded.add(snapshot);
                    return "{}".getBytes(StandardCharsets.UTF_8);
                }, s, clock);
    }

    @Test
    void exportListsBooksInReadingOrderWithAllChapters() {
        Story saga = stories.create(new StoryDraft("Saga", "saga", null));
        Book epilogue = books.create(saga.getId(), new BookDraft(BookKind.EPILOGUE, "Fin", "fin", null));
        Book book = books.create(saga.getId(), new BookDraft(BookKind.BOOK, "Uno", "uno", null));
        Book prologue = books.create(saga.getId(), new BookDraft(BookKind.PROLOGUE, "Inicio", "inicio", null));
        chapters.create(book.getId(), new ChapterDraft("Borrador", "borrador", TEXT, 0));

        StoryExport result = export.execute(saga.getId());

        assertThat(result.parts()).extracting(p -> p.book().getId())
                .containsExactly(prologue.getId(), book.getId(), epilogue.getId());
        assertThat(result.parts().get(1).chapters()).singleElement()
                .satisfies(c -> assertThat(c.getContent()).isEqualTo(TEXT));
        assertThatThrownBy(() -> export.execute(UUID.randomUUID())).isInstanceOf(StoryNotFoundException.class);
    }

    @Test
    void snapshotIncludesDraftChaptersWithTheirText() {
        Story saga = stories.create(new StoryDraft("Saga", "saga", null));
        Book book = books.create(saga.getId(), new BookDraft(BookKind.BOOK, "Uno", "uno", null));
        chapters.create(book.getId(), new ChapterDraft("Borrador", "borrador", TEXT, 0));

        SiteSnapshot snapshot = backups(storage).snapshot();

        assertThat(snapshot.stories()).hasSize(1);
        assertThat(snapshot.books()).hasSize(1);
        assertThat(snapshot.hiddenClips()).containsExactly("HiddenClip");
        assertThat(snapshot.chapters()).singleElement().satisfies(c -> assertThat(c.getContent()).isEqualTo(TEXT));
    }

    @Test
    void storesWithADatedNameAndKeepsOnlyTheMostRecent() {
        BackupSiteUseCase useCase = backups(storage);
        for (int i = 0; i < BackupSiteUseCase.KEEP + 3; i++) {
            useCase.createNow();
            clock.advance(Duration.ofDays(7));
        }

        List<BackupFile> saved = useCase.list();
        assertThat(saved).hasSize(BackupSiteUseCase.KEEP);
        assertThat(saved.getFirst().name()).isEqualTo("backup-20270318T100000Z.json");
        assertThat(useCase.latest()).isEqualTo(Instant.parse("2027-03-18T10:00:00Z"));
        assertThat(useCase.read("backup-20270318T100000Z.json")).isEqualTo("{}".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void readsOnlyGeneratedNames() {
        BackupSiteUseCase useCase = backups(storage);

        assertThatThrownBy(() -> useCase.read("../story-images/x.json")).isInstanceOf(BackupNotFoundException.class);
        assertThatThrownBy(() -> useCase.read("backup-20261210T100000Z.json"))
                .isInstanceOf(BackupNotFoundException.class);
    }

    @Test
    void withoutStorageOnlyTheDirectDownloadWorks() {
        BackupSiteUseCase useCase = backups(new FakeBackups(false));

        assertThat(useCase.download()).isNotEmpty();
        assertThatThrownBy(useCase::createNow).isInstanceOf(BackupStorageNotConfiguredException.class);
        assertThatThrownBy(useCase::list).isInstanceOf(BackupStorageNotConfiguredException.class);
    }

    private static final class FakeBackups implements BackupStorage {
        private final boolean configured;
        private final Map<String, byte[]> files = new LinkedHashMap<>();

        FakeBackups(boolean configured) {
            this.configured = configured;
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public void store(String name, byte[] content) {
            files.put(name, content);
        }

        @Override
        public List<BackupFile> list() {
            return files.entrySet().stream()
                    .map(e -> new BackupFile(e.getKey(), e.getValue().length, Instant.parse(
                            e.getKey().replaceAll("backup-(\\d{4})(\\d{2})(\\d{2})T(\\d{2})(\\d{2})(\\d{2})Z\\.json",
                                    "$1-$2-$3T$4:$5:$6Z"))))
                    .sorted(Comparator.comparing(BackupFile::createdAt).reversed()).toList();
        }

        @Override
        public Optional<byte[]> read(String name) {
            return Optional.ofNullable(files.get(name));
        }

        @Override
        public void delete(List<String> names) {
            names.forEach(files::remove);
        }
    }

    private static final class NoLinks implements SocialLinkRepository {
        @Override
        public List<SocialLink> findAllOrdered() {
            return List.of();
        }

        @Override
        public Optional<SocialLink> findById(UUID id) {
            return Optional.empty();
        }

        @Override
        public SocialLink save(SocialLink link) {
            return link;
        }

        @Override
        public void saveAll(List<SocialLink> links) {
            // sin datos
        }

        @Override
        public void deleteById(UUID id) {
            // sin datos
        }
    }

    private static final class NoImages implements StoryImageRepository {
        @Override
        public StoryImage save(StoryImage image) {
            return image;
        }

        @Override
        public List<StoryImage> findAll() {
            return List.of();
        }

        @Override
        public Map<String, StoryImage> findBySha256(Collection<String> sha256) {
            return Map.of();
        }
    }
}

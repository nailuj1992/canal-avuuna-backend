package co.com.canalavuuna.usecase.backup;

import co.com.canalavuuna.model.backup.BackupFile;
import co.com.canalavuuna.model.backup.SiteSnapshot;
import co.com.canalavuuna.model.backup.exceptions.BackupNotFoundException;
import co.com.canalavuuna.model.backup.exceptions.BackupStorageNotConfiguredException;
import co.com.canalavuuna.model.backup.gateways.BackupStorage;
import co.com.canalavuuna.model.backup.gateways.SnapshotEncoder;
import co.com.canalavuuna.model.image.gateways.StoryImageRepository;
import co.com.canalavuuna.model.link.gateways.SocialLinkRepository;
import co.com.canalavuuna.model.story.gateways.BookRepository;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.story.gateways.StoryRepository;
import co.com.canalavuuna.model.twitch.gateways.TwitchClipRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Respaldo de todo lo que solo vive en la base de datos (ver {@link SiteSnapshot}). Se descarga desde el panel y se
 * guarda cada semana en un bucket privado; se conservan los {@value #KEEP} mas recientes.
 */
public class BackupSiteUseCase {

    public static final int KEEP = 12;

    private final SocialLinkRepository links;
    private final StoryRepository stories;
    private final BookRepository books;
    private final ChapterRepository chapters;
    private final StoryImageRepository images;
    private final TwitchClipRepository clips;
    private final SnapshotEncoder encoder;
    private final BackupStorage storage;
    private final Clock clock;

    public BackupSiteUseCase(SocialLinkRepository links, StoryRepository stories, BookRepository books,
                             ChapterRepository chapters, StoryImageRepository images, TwitchClipRepository clips,
                             SnapshotEncoder encoder, BackupStorage storage, Clock clock) {
        this.links = links;
        this.stories = stories;
        this.books = books;
        this.chapters = chapters;
        this.images = images;
        this.clips = clips;
        this.encoder = encoder;
        this.storage = storage;
        this.clock = clock;
    }

    public SiteSnapshot snapshot() {
        return new SiteSnapshot(clock.instant(), links.findAllOrdered(), stories.findAllOrdered(), books.findAll(),
                chapters.findAll(), images.findAll(), clips.hiddenIds());
    }

    /** El respaldo de este momento, listo para descargar (no se guarda). */
    public byte[] download() {
        return encoder.encode(snapshot());
    }

    public boolean isStorageConfigured() {
        return storage.isConfigured();
    }

    /** Guarda un respaldo nuevo y borra los que pasen de {@value #KEEP}. */
    public BackupFile createNow() {
        requireStorage();
        SiteSnapshot snapshot = snapshot();
        byte[] content = encoder.encode(snapshot);
        String name = BackupFile.nameFor(snapshot.createdAt());
        storage.store(name, content);
        prune();
        return new BackupFile(name, content.length, snapshot.createdAt());
    }

    public List<BackupFile> list() {
        requireStorage();
        return storage.list();
    }

    public byte[] read(String name) {
        requireStorage();
        if (!BackupFile.isValidName(name)) {
            throw new BackupNotFoundException();
        }
        return storage.read(name).orElseThrow(BackupNotFoundException::new);
    }

    /** Fecha del ultimo respaldo guardado, o null si no hay ninguno. */
    public Instant latest() {
        List<BackupFile> saved = storage.list();
        return saved.isEmpty() ? null : saved.getFirst().createdAt();
    }

    private void prune() {
        List<String> old = storage.list().stream().skip(KEEP).map(BackupFile::name).toList();
        if (!old.isEmpty()) {
            storage.delete(old);
        }
    }

    private void requireStorage() {
        if (!storage.isConfigured()) {
            throw new BackupStorageNotConfiguredException();
        }
    }
}

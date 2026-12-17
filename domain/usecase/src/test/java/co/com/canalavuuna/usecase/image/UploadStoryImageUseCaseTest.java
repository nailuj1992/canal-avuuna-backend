package co.com.canalavuuna.usecase.image;

import co.com.canalavuuna.model.image.StoryImage;
import co.com.canalavuuna.model.image.exceptions.ImageStorageNotConfiguredException;
import co.com.canalavuuna.model.image.exceptions.ImageTooLargeException;
import co.com.canalavuuna.model.image.exceptions.InvalidImageException;
import co.com.canalavuuna.model.image.gateways.ImageStorage;
import co.com.canalavuuna.model.image.gateways.StoryImageRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UploadStoryImageUseCaseTest {

    private static final String PREFIX = "https://abc.supabase.co/storage/v1/object/public/story-images/";
    private static final UUID ID = UUID.fromString("0190f000-0000-7000-8000-000000000001");
    private static final byte[] PNG = withHeader(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
    private static final byte[] WEBP = withHeader(new byte[]{'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B', 'P'});

    private final FakeStorage storage = new FakeStorage(true);
    private final List<StoryImage> saved = new ArrayList<>();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);

    private UploadStoryImageUseCase useCase(FakeStorage s) {
        return new UploadStoryImageUseCase(s, new StoryImageRepository() {
            @Override
            public StoryImage save(StoryImage image) {
                saved.add(image);
                return image;
            }

            @Override
            public List<StoryImage> findAll() {
                return List.copyOf(saved);
            }

            @Override
            public Map<String, StoryImage> findBySha256(Collection<String> sha256) {
                Map<String, StoryImage> found = new HashMap<>();
                saved.stream().filter(i -> sha256.contains(i.sha256())).forEach(i -> found.putIfAbsent(i.sha256(), i));
                return found;
            }
        }, () -> ID, clock);
    }

    private static byte[] withHeader(byte[] header) {
        byte[] content = Arrays.copyOf(header, 64);
        return content;
    }

    @Test
    void storesUnderServerChosenNameWithDetectedType() {
        StoryImage image = useCase(storage).execute(WEBP);

        assertThat(image.path()).isEqualTo("chapters/2026/" + ID + ".webp");
        assertThat(image.url()).isEqualTo(PREFIX + image.path());
        assertThat(image.contentType()).isEqualTo("image/webp");
        assertThat(storage.stored).containsExactly(image.path() + "|image/webp");
        assertThat(saved).containsExactly(image);
        assertThat(image.sha256()).hasSize(64).matches("[0-9a-f]+");
        assertThat(useCase(storage).execute(PNG).contentType()).isEqualTo("image/png");
    }

    @Test
    void rejectsNonImagesOversizedFilesAndMissingStorage() {
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg' onload='alert(1)'/>".getBytes();
        assertThatThrownBy(() -> useCase(storage).execute(svg)).isInstanceOf(InvalidImageException.class);
        assertThatThrownBy(() -> useCase(storage).execute(new byte[0])).isInstanceOf(InvalidImageException.class);
        assertThatThrownBy(() -> useCase(storage).execute(Arrays.copyOf(PNG, UploadStoryImageUseCase.MAX_BYTES + 1)))
                .isInstanceOf(ImageTooLargeException.class);
        assertThatThrownBy(() -> useCase(new FakeStorage(false)).execute(PNG))
                .isInstanceOf(ImageStorageNotConfiguredException.class);
        assertThat(storage.stored).isEmpty();
        assertThat(useCase(new FakeStorage(false)).imageUrlPrefix()).isEmpty();
        assertThat(useCase(storage).imageUrlPrefix()).contains(PREFIX);
    }

    private static final class FakeStorage implements ImageStorage {
        final boolean configured;
        final List<String> stored = new ArrayList<>();

        FakeStorage(boolean configured) {
            this.configured = configured;
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public String publicUrlPrefix() {
            return configured ? PREFIX : null;
        }

        @Override
        public String store(String path, byte[] content, String contentType) {
            stored.add(path + "|" + contentType);
            return PREFIX + path;
        }

        @Override
        public String storeIfAbsent(String path, byte[] content, String contentType) {
            if (!stored.contains(path + "|" + contentType)) {
                stored.add(path + "|" + contentType);
            }
            return PREFIX + path;
        }
    }
}

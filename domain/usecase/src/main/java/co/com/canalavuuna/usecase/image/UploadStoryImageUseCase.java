package co.com.canalavuuna.usecase.image;

import co.com.canalavuuna.model.image.ImageFormat;
import co.com.canalavuuna.model.image.StoryImage;
import co.com.canalavuuna.model.image.exceptions.ImageStorageNotConfiguredException;
import co.com.canalavuuna.model.image.exceptions.ImageTooLargeException;
import co.com.canalavuuna.model.image.exceptions.InvalidImageException;
import co.com.canalavuuna.model.image.gateways.ImageStorage;
import co.com.canalavuuna.model.image.gateways.StoryImageRepository;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Sube una imagen para los capitulos. El formato sale de los bytes (no del nombre ni del Content-Type del cliente) y
 * el nombre lo pone el servidor ({@code chapters/2026/<uuid>.webp}): nadie elige rutas ni pisa archivos.
 */
public class UploadStoryImageUseCase {

    public static final int MAX_BYTES = 5 * 1024 * 1024;

    private final ImageStorage storage;
    private final StoryImageRepository images;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public UploadStoryImageUseCase(ImageStorage storage, StoryImageRepository images, IdGenerator idGenerator,
                                   Clock clock) {
        this.storage = storage;
        this.images = images;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public StoryImage execute(byte[] content) {
        if (!storage.isConfigured()) {
            throw new ImageStorageNotConfiguredException();
        }
        if (content == null || content.length == 0) {
            throw new InvalidImageException();
        }
        if (content.length > MAX_BYTES) {
            throw new ImageTooLargeException();
        }
        ImageFormat format = ImageFormat.detect(content).orElseThrow(InvalidImageException::new);
        UUID id = idGenerator.newId();
        Instant now = clock.instant();
        String path = "chapters/" + now.atZone(ZoneOffset.UTC).getYear() + "/" + id + "." + format.extension();
        String url = storage.store(path, content, format.contentType());
        return images.save(new StoryImage(id, path, url, format.contentType(), content.length, now, sha256(content)));
    }

    /** Las imagenes de los capitulos solo pueden venir de aqui; vacio si no hay almacenamiento configurado. */
    public Optional<String> imageUrlPrefix() {
        return storage.isConfigured() ? Optional.ofNullable(storage.publicUrlPrefix()) : Optional.empty();
    }

    /** Huella del archivo: la sincronizacion de documentos reutiliza las imagenes ya subidas con la misma. */
    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

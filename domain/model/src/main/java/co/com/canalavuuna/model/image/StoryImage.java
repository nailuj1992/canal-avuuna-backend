package co.com.canalavuuna.model.image;

import java.time.Instant;
import java.util.UUID;

/**
 * Imagen subida para los relatos: {@code path} dentro del bucket y {@code url} publica para mostrarla.
 *
 * @param sha256 huella del archivo (hex); null en las subidas anteriores a la sincronizacion de documentos.
 */
public record StoryImage(UUID id, String path, String url, String contentType, long sizeBytes, Instant createdAt,
                         String sha256) {

    public StoryImage(UUID id, String path, String url, String contentType, long sizeBytes, Instant createdAt) {
        this(id, path, url, contentType, sizeBytes, createdAt, null);
    }
}

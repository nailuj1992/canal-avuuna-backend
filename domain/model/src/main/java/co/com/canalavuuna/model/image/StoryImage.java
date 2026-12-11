package co.com.canalavuuna.model.image;

import java.time.Instant;
import java.util.UUID;

/** Imagen subida para los relatos: {@code path} dentro del bucket y {@code url} publica para mostrarla. */
public record StoryImage(UUID id, String path, String url, String contentType, long sizeBytes, Instant createdAt) {
}

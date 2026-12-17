package co.com.canalavuuna.model.sync;

import java.util.Arrays;
import java.util.Objects;

/** Imagen recibida en una sesion y aun no subida al almacenamiento (se sube al aplicar, si se usa). */
public record StagedImage(String sha256, String contentType, byte[] data) {

    @Override
    public boolean equals(Object other) {
        return other instanceof StagedImage image && Objects.equals(sha256, image.sha256)
                && Objects.equals(contentType, image.contentType) && Arrays.equals(data, image.data);
    }

    @Override
    public int hashCode() {
        return Objects.hash(sha256, contentType, Arrays.hashCode(data));
    }

    @Override
    public String toString() {
        return "StagedImage[sha256=" + sha256 + ", contentType=" + contentType + ", bytes="
                + (data == null ? 0 : data.length) + "]";
    }
}

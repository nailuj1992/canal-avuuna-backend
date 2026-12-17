package co.com.canalavuuna.model.sync;

/** Imagen recibida en una sesion y aun no subida al almacenamiento (se sube al aplicar, si se usa). */
public record StagedImage(String sha256, String contentType, byte[] data) {
}

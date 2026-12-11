package co.com.canalavuuna.model.image.gateways;

/** Almacenamiento publico de imagenes (Supabase Storage). */
public interface ImageStorage {

    boolean isConfigured();

    /** Comienzo de toda URL publica de este almacenamiento ("https://.../public/bucket/"), o null sin configurar. */
    String publicUrlPrefix();

    /** Guarda el archivo y devuelve su URL publica. */
    String store(String path, byte[] content, String contentType);
}

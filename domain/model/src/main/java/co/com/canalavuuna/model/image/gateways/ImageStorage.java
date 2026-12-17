package co.com.canalavuuna.model.image.gateways;

/** Almacenamiento publico de imagenes (Supabase Storage). */
public interface ImageStorage {

    boolean isConfigured();

    /** Comienzo de toda URL publica de este almacenamiento ("https://.../public/bucket/"), o null sin configurar. */
    String publicUrlPrefix();

    /** Guarda el archivo y devuelve su URL publica. */
    String store(String path, byte[] content, String contentType);

    /**
     * Como {@link #store} para rutas que dependen del contenido (su huella): si el archivo ya existe es el mismo, asi
     * que no es un error. Nunca reemplaza ni borra nada.
     */
    String storeIfAbsent(String path, byte[] content, String contentType);
}

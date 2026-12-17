package co.com.canalavuuna.storage;

import co.com.canalavuuna.model.image.exceptions.ImageUploadFailedException;
import co.com.canalavuuna.model.image.gateways.ImageStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

/**
 * Sube imagenes a Supabase Storage por su API REST. El bucket es publico (las imagenes se leen sin clave desde el
 * CDN de Supabase) y se crea la primera vez que hace falta. Los archivos nunca se reemplazan: cada subida tiene un
 * nombre nuevo, asi que pueden cachearse un año.
 *
 * <p>La clave va solo en cabeceras; los errores llevan el estado y el cuerpo de la respuesta, nunca la clave.
 */
@Component
public class SupabaseImageStorage implements ImageStorage {

    private static final Logger log = LoggerFactory.getLogger(SupabaseImageStorage.class);
    private static final int MAX_ERROR_BODY = 300;
    static final String ALLOWED_TYPES = "[\"image/jpeg\",\"image/png\",\"image/webp\",\"image/gif\"]";

    private final SupabaseStorageProperties properties;
    private final HttpClient http;

    public SupabaseImageStorage(SupabaseStorageProperties properties) {
        this.properties = properties;
        this.http = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    }

    @Override
    public boolean isConfigured() {
        return properties.configured();
    }

    @Override
    public String publicUrlPrefix() {
        return properties.configured()
                ? properties.supabaseUrl() + "/storage/v1/object/public/" + properties.bucket() + "/"
                : null;
    }

    @Override
    public String store(String path, byte[] content, String contentType) {
        HttpResponse<String> response = upload(path, content, contentType);
        if (isMissingBucket(response)) {
            createBucket();
            response = upload(path, content, contentType);
        }
        if (response.statusCode() / 100 != 2) {
            throw new ImageUploadFailedException("upload " + describe(response), null);
        }
        return publicUrlPrefix() + path;
    }

    @Override
    public String storeIfAbsent(String path, byte[] content, String contentType) {
        HttpResponse<String> response = upload(path, content, contentType);
        if (isMissingBucket(response)) {
            createBucket();
            response = upload(path, content, contentType);
        }
        // La ruta depende del contenido (su huella): si ya existe, es el mismo archivo. Nunca se reemplaza.
        if (response.statusCode() / 100 != 2 && !isDuplicate(response)) {
            throw new ImageUploadFailedException("upload " + describe(response), null);
        }
        return publicUrlPrefix() + path;
    }

    /** Supabase responde 409, o 400 con "Duplicate"/"already exists", si el archivo ya existe (sin upsert). */
    static boolean isDuplicate(HttpResponse<String> response) {
        String body = response.body() == null ? "" : response.body();
        return response.statusCode() == 409 || ((response.statusCode() == 400)
                && (body.contains("Duplicate") || body.contains("already exists") || body.contains("\"409\"")));
    }

    private HttpResponse<String> upload(String path, byte[] content, String contentType) {
        HttpRequest request = authorized(URI.create(properties.supabaseUrl() + "/storage/v1/object/"
                + properties.bucket() + "/" + path))
                .header("Content-Type", contentType)
                .header("Cache-Control", "max-age=31536000")
                .header("x-upsert", "false")
                .POST(HttpRequest.BodyPublishers.ofByteArray(content))
                .build();
        return send(request, "upload");
    }

    private void createBucket() {
        log.info("Creating public Supabase Storage bucket '{}'", properties.bucket());
        String body = "{\"id\":\"" + properties.bucket() + "\",\"name\":\"" + properties.bucket()
                + "\",\"public\":true,\"file_size_limit\":5242880,\"allowed_mime_types\":" + ALLOWED_TYPES + "}";
        HttpResponse<String> response = send(authorized(URI.create(properties.supabaseUrl() + "/storage/v1/bucket"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(), "create bucket");
        // 409/400 "already exists": otra peticion lo creo al mismo tiempo; sigue.
        if (response.statusCode() / 100 != 2 && !response.body().contains("already exists")) {
            throw new ImageUploadFailedException("create bucket " + describe(response), null);
        }
    }

    /** Supabase responde "Bucket not found" (con estado 400 o 404 segun la version). */
    static boolean isMissingBucket(HttpResponse<String> response) {
        return (response.statusCode() == 400 || response.statusCode() == 404)
                && response.body() != null && response.body().contains("Bucket not found");
    }

    private HttpRequest.Builder authorized(URI uri) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri).timeout(properties.timeout())
                .header("apikey", properties.serviceKey());
        // Las claves antiguas (service_role) son JWT y van tambien como Bearer. Las nuevas (sb_secret_...) no son JWT:
        // el gateway de Supabase las acepta solo en "apikey".
        if (properties.serviceKey().startsWith("eyJ")) {
            builder.header("Authorization", "Bearer " + properties.serviceKey());
        }
        return builder;
    }

    private HttpResponse<String> send(HttpRequest request, String operation) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ImageUploadFailedException(operation + " failed: " + e.getClass().getSimpleName(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ImageUploadFailedException(operation + " interrupted", e);
        }
    }

    private static String describe(HttpResponse<String> response) {
        String body = response.body() == null ? "" : response.body();
        return "HTTP " + response.statusCode() + ": "
                + (body.length() > MAX_ERROR_BODY ? body.substring(0, MAX_ERROR_BODY) : body);
    }
}

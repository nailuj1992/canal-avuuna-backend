package co.com.canalavuuna.storage;

import co.com.canalavuuna.model.backup.BackupFile;
import co.com.canalavuuna.model.backup.exceptions.BackupFailedException;
import co.com.canalavuuna.model.backup.gateways.BackupStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Respaldos en un bucket PRIVADO de Supabase Storage: solo se leen con la clave del back. El bucket se crea la primera
 * vez (privado, solo JSON). Mismo manejo de la clave que {@link SupabaseImageStorage}: solo en cabeceras, nunca en
 * mensajes de error.
 */
@Component
public class SupabaseBackupStorage implements BackupStorage {

    private static final Logger log = LoggerFactory.getLogger(SupabaseBackupStorage.class);
    private static final int MAX_ERROR_BODY = 300;
    private static final long MAX_FILE_BYTES = 50L * 1024 * 1024;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");

    private final SupabaseStorageProperties properties;
    private final HttpClient http;
    private final JsonMapper json = JsonMapper.builder().build();

    public SupabaseBackupStorage(SupabaseStorageProperties properties) {
        this.properties = properties;
        this.http = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    }

    @Override
    public boolean isConfigured() {
        return properties.configured();
    }

    @Override
    public void store(String name, byte[] content) {
        HttpResponse<String> response = upload(name, content);
        if (SupabaseImageStorage.isMissingBucket(response)) {
            createBucket();
            response = upload(name, content);
        }
        if (response.statusCode() / 100 != 2) {
            throw new BackupFailedException("upload " + describe(response), null);
        }
    }

    @Override
    public List<BackupFile> list() {
        ObjectNode body = json.createObjectNode();
        body.put("prefix", "");
        body.put("limit", 1000);
        body.put("offset", 0);
        body.putObject("sortBy").put("column", "name").put("order", "desc");
        HttpResponse<String> response = send(authorized(objectUri("list/", ""))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), "list");
        if (SupabaseImageStorage.isMissingBucket(response)) {
            return List.of();
        }
        if (response.statusCode() / 100 != 2) {
            throw new BackupFailedException("list " + describe(response), null);
        }
        List<BackupFile> files = new ArrayList<>();
        for (JsonNode item : json.readTree(response.body())) {
            String name = item.path("name").asString("");
            if (BackupFile.isValidName(name)) {
                files.add(new BackupFile(name, item.path("metadata").path("size").asLong(0), createdAt(name)));
            }
        }
        files.sort(Comparator.comparing(BackupFile::createdAt).reversed());
        return files;
    }

    @Override
    public Optional<byte[]> read(String name) {
        HttpResponse<byte[]> response = sendBytes(authorized(objectUri("authenticated/", name)).GET().build());
        if (response.statusCode() == 400 || response.statusCode() == 404) {
            return Optional.empty();
        }
        if (response.statusCode() / 100 != 2) {
            throw new BackupFailedException("download HTTP " + response.statusCode(), null);
        }
        return Optional.of(response.body());
    }

    @Override
    public void delete(List<String> names) {
        ObjectNode body = json.createObjectNode();
        ArrayNode prefixes = body.putArray("prefixes");
        names.forEach(prefixes::add);
        HttpResponse<String> response = send(authorized(URI.create(properties.supabaseUrl() + "/storage/v1/object/"
                + properties.backupBucket()))
                .header("Content-Type", "application/json")
                .method("DELETE", HttpRequest.BodyPublishers.ofString(body.toString())).build(), "delete");
        if (response.statusCode() / 100 != 2) {
            // No es grave: quedan respaldos de mas. Se reintenta en el siguiente.
            log.warn("Old backups not deleted: {}", describe(response));
        }
    }

    private HttpResponse<String> upload(String name, byte[] content) {
        return send(authorized(objectUri("", name))
                .header("Content-Type", "application/json")
                .header("x-upsert", "false")
                .POST(HttpRequest.BodyPublishers.ofByteArray(content)).build(), "upload");
    }

    private void createBucket() {
        log.info("Creating private Supabase Storage bucket '{}' for backups", properties.backupBucket());
        ObjectNode body = json.createObjectNode();
        body.put("id", properties.backupBucket());
        body.put("name", properties.backupBucket());
        body.put("public", false);
        body.put("file_size_limit", MAX_FILE_BYTES);
        body.putArray("allowed_mime_types").add("application/json");
        HttpResponse<String> response = send(authorized(URI.create(properties.supabaseUrl() + "/storage/v1/bucket"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), "create bucket");
        if (response.statusCode() / 100 != 2 && !response.body().contains("already exists")) {
            throw new BackupFailedException("create bucket " + describe(response), null);
        }
    }

    private URI objectUri(String kind, String name) {
        return URI.create(properties.supabaseUrl() + "/storage/v1/object/" + kind + properties.backupBucket()
                + (name.isEmpty() ? "" : "/" + name));
    }

    static Instant createdAt(String name) {
        String stamp = name.substring("backup-".length(), name.length() - ".json".length());
        return LocalDateTime.parse(stamp, STAMP).toInstant(ZoneOffset.UTC);
    }

    private HttpRequest.Builder authorized(URI uri) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri).timeout(properties.timeout())
                .header("apikey", properties.serviceKey());
        if (properties.serviceKey().startsWith("eyJ")) {
            builder.header("Authorization", "Bearer " + properties.serviceKey());
        }
        return builder;
    }

    private HttpResponse<String> send(HttpRequest request, String operation) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new BackupFailedException(operation + " failed: " + e.getClass().getSimpleName(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BackupFailedException(operation + " interrupted", e);
        }
    }

    private HttpResponse<byte[]> sendBytes(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new BackupFailedException("download failed: " + e.getClass().getSimpleName(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BackupFailedException("download interrupted", e);
        }
    }

    private static String describe(HttpResponse<String> response) {
        String body = response.body() == null ? "" : response.body();
        return "HTTP " + response.statusCode() + ": "
                + (body.length() > MAX_ERROR_BODY ? body.substring(0, MAX_ERROR_BODY) : body);
    }
}

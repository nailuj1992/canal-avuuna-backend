package co.com.canalavuuna.storage;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Contra un servidor HTTP local que imita la API de Supabase Storage. */
class SupabaseBackupStorageTest {

    private static final String KEY = "sb_secret_test";

    private HttpServer server;
    private final List<String> calls = new ArrayList<>();
    private final Map<String, String> bucketBodies = new HashMap<>();
    private boolean bucketExists;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            calls.add(exchange.getRequestMethod() + " " + path);
            int status;
            String response;
            if (path.equals("/storage/v1/bucket")) {
                bucketExists = true;
                bucketBodies.put("bucket", body);
                status = 200;
                response = "{}";
            } else if (!bucketExists) {
                status = 400;
                response = "{\"error\":\"Bucket not found\"}";
            } else if (path.startsWith("/storage/v1/object/list/")) {
                status = 200;
                response = "[{\"name\":\"backup-20261204T080000Z.json\",\"metadata\":{\"size\":10}},"
                        + "{\"name\":\"otro.txt\",\"metadata\":{\"size\":1}},"
                        + "{\"name\":\"backup-20261211T080000Z.json\",\"metadata\":{\"size\":20}}]";
            } else if (path.startsWith("/storage/v1/object/authenticated/")) {
                boolean found = path.endsWith("backup-20261211T080000Z.json");
                status = found ? 200 : 400;
                response = found ? "{\"ok\":true}" : "{\"error\":\"not_found\"}";
            } else {
                status = 200;
                response = "{}";
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private SupabaseBackupStorage storage() {
        return new SupabaseBackupStorage(new SupabaseStorageProperties(
                "http://127.0.0.1:" + server.getAddress().getPort(), KEY, null, null, Duration.ofSeconds(5)));
    }

    @Test
    void createsAPrivateBucketOnFirstStore() {
        storage().store("backup-20261211T080000Z.json", "{}".getBytes(StandardCharsets.UTF_8));

        assertThat(calls).containsExactly("POST /storage/v1/object/backups/backup-20261211T080000Z.json",
                "POST /storage/v1/bucket", "POST /storage/v1/object/backups/backup-20261211T080000Z.json");
        assertThat(bucketBodies.get("bucket")).contains("\"public\":false").contains("application/json");
    }

    @Test
    void listIsEmptyWithoutBucketAndIgnoresForeignFiles() {
        assertThat(storage().list()).isEmpty();

        bucketExists = true;
        assertThat(storage().list()).extracting(f -> f.name() + ":" + f.sizeBytes() + ":" + f.createdAt())
                .containsExactly("backup-20261211T080000Z.json:20:" + Instant.parse("2026-12-11T08:00:00Z"),
                        "backup-20261204T080000Z.json:10:" + Instant.parse("2026-12-04T08:00:00Z"));
    }

    @Test
    void readReturnsEmptyWhenMissing() {
        bucketExists = true;

        assertThat(storage().read("backup-20261211T080000Z.json")).isPresent();
        assertThat(storage().read("backup-20260101T080000Z.json")).isEmpty();
    }
}

package co.com.canalavuuna.storage;

import co.com.canalavuuna.model.image.exceptions.ImageUploadFailedException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Contra un servidor local que imita la API de Supabase Storage. */
class SupabaseImageStorageTest {

    private static final String KEY = "sb_secret_test_value";
    private HttpServer server;
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private final AtomicBoolean bucketExists = new AtomicBoolean(false);
    private volatile int uploadStatus = 200;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/storage/v1/", exchange -> {
            String line = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath()
                    + " apikey=" + exchange.getRequestHeaders().getFirst("apikey")
                    + " auth=" + exchange.getRequestHeaders().getFirst("Authorization")
                    + " type=" + exchange.getRequestHeaders().getFirst("Content-Type");
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(line);
            int status;
            String response;
            if (exchange.getRequestURI().getPath().equals("/storage/v1/bucket")) {
                bucketExists.set(true);
                status = 200;
                response = "{\"name\":\"story-images\"}";
                requests.add("bucket-body " + body);
            } else if (!bucketExists.get()) {
                status = 400;
                response = "{\"statusCode\":\"404\",\"error\":\"Bucket not found\",\"message\":\"Bucket not found\"}";
            } else {
                status = uploadStatus;
                response = status == 200 ? "{\"Key\":\"x\"}" : "{\"error\":\"Duplicate\"}";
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

    private SupabaseImageStorage storage(String key) {
        return new SupabaseImageStorage(new SupabaseStorageProperties(
                "http://127.0.0.1:" + server.getAddress().getPort() + "/", key, null, null, Duration.ofSeconds(5)));
    }

    @Test
    void createsTheBucketOnceAndUploadsWithApiKeyOnly() {
        String url = storage(KEY).store("chapters/2026/a.webp", new byte[]{1, 2, 3}, "image/webp");

        assertThat(url).endsWith("/storage/v1/object/public/story-images/chapters/2026/a.webp");
        assertThat(requests.get(0)).startsWith("POST /storage/v1/object/story-images/chapters/2026/a.webp");
        assertThat(requests.get(1)).startsWith("POST /storage/v1/bucket").contains("apikey=" + KEY)
                .contains("auth=null");
        assertThat(requests.get(2)).contains("\"public\":true").contains("image/webp");
        assertThat(requests.get(3)).startsWith("POST /storage/v1/object/story-images/chapters/2026/a.webp")
                .contains("type=image/webp");

        storage(KEY).store("chapters/2026/b.png", new byte[]{1}, "image/png");
        assertThat(requests).hasSize(5);
    }

    @Test
    void legacyJwtKeysAlsoGoAsBearer() {
        bucketExists.set(true);
        storage("eyJhbGciOi.test.key").store("a.png", new byte[]{1}, "image/png");
        assertThat(requests.get(0)).contains("auth=Bearer eyJhbGciOi.test.key");
    }

    @Test
    void failuresNeverExposeTheKey() {
        bucketExists.set(true);
        uploadStatus = 409;
        assertThatThrownBy(() -> storage(KEY).store("a.png", new byte[]{1}, "image/png"))
                .isInstanceOf(ImageUploadFailedException.class)
                .satisfies(e -> assertThat(String.valueOf(e) + e.getMessage()).doesNotContain(KEY));
    }

    @Test
    void storeIfAbsentAcceptsAnExistingFileButNotOtherErrors() {
        bucketExists.set(true);
        uploadStatus = 400;
        String url = storage(KEY).storeIfAbsent("chapters/sync/abc.png", new byte[]{1}, "image/png");
        assertThat(url).endsWith("/story-images/chapters/sync/abc.png");
        assertThat(requests.getFirst()).contains("POST /storage/v1/object/story-images/chapters/sync/abc.png");

        uploadStatus = 500;
        assertThatThrownBy(() -> storage(KEY).storeIfAbsent("chapters/sync/abc.png", new byte[]{1}, "image/png"))
                .isInstanceOf(ImageUploadFailedException.class);
    }

    @Test
    void notConfiguredWithoutUrlOrKey() {
        SupabaseImageStorage none = new SupabaseImageStorage(new SupabaseStorageProperties(null, null, null, null, null));
        assertThat(none.isConfigured()).isFalse();
        assertThat(none.publicUrlPrefix()).isNull();
        assertThat(new SupabaseStorageProperties("https://x.supabase.co", KEY, null, null, null).toString())
                .doesNotContain(KEY);
    }
}

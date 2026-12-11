package co.com.canalavuuna.integration;

import co.com.canalavuuna.MainApplication;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.model.youtube.Playlist;
import co.com.canalavuuna.model.youtube.Video;
import co.com.canalavuuna.model.youtube.gateways.VideoCatalogRepository;
import co.com.canalavuuna.usecase.admin.AuthenticateAdminUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Catalogo de YouTube servido desde la base (sin la API real: YOUTUBE_API_KEY vacia). Necesita Docker. */
@EnabledIf(value = "dockerAvailable", disabledReason = "Docker is not available")
@SpringBootTest(classes = MainApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "auth.jwt.secret=integration-test-secret-0123456789abcdef",
                "app.admin.allowed-github-ids=1001",
                "app.frontend-url=http://front.test",
                "app.cors.allowed-origins=http://front.test",
                "app.youtube.api-key=",
                "spring.security.oauth2.client.registration.github.client-id=test-client-id",
                "spring.security.oauth2.client.registration.github.client-secret=test-client-secret"
        })
class YoutubeCatalogIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static boolean dockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable e) {
            return false;
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        if (!POSTGRES.isRunning()) {
            POSTGRES.start();
        }
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @LocalServerPort
    int port;

    @Autowired
    VideoCatalogRepository catalog;

    @Autowired
    AuthenticateAdminUseCase authenticateAdmin;

    private final HttpClient http = HttpClient.newHttpClient();

    private static Video video(String id, boolean isShort, String date) {
        return new Video(id, "Title " + id, Instant.parse(date), isShort ? 40 : 600, null, 1L, isShort, true);
    }

    @BeforeEach
    void seed() {
        catalog.replaceCatalog(
                List.of(video("oldvideo001", false, "2025-01-01T00:00:00Z"),
                        video("newvideo001", false, "2026-01-01T00:00:00Z"),
                        video("ashort00001", true, "2026-02-01T00:00:00Z")),
                List.of(new Playlist("PLsaga", "Saga", null, null, Instant.parse("2026-01-01T00:00:00Z"),
                        List.of("ashort00001", "oldvideo001"))));
    }

    @Test
    void servesVideosShortsAndPlaylistsInOrder() throws Exception {
        String videos = get("/api/public/videos").body();
        assertThat(videos.indexOf("newvideo001")).isLessThan(videos.indexOf("oldvideo001"));
        assertThat(videos).doesNotContain("ashort00001").contains("\"total\":2");

        assertThat(get("/api/public/videos?order=oldest").body().indexOf("oldvideo001"))
                .isLessThan(get("/api/public/videos?order=oldest").body().indexOf("newvideo001"));
        assertThat(get("/api/public/videos?kind=short").body()).contains("ashort00001", "\"kind\":\"SHORT\"");
        assertThat(get("/api/public/videos?page=abc&size=-5").statusCode()).isEqualTo(200);

        assertThat(get("/api/public/playlists").body()).contains("PLsaga", "\"videoCount\":2");
        String playlist = get("/api/public/playlists/PLsaga").body();
        assertThat(playlist.indexOf("ashort00001")).isLessThan(playlist.indexOf("oldvideo001"));
        assertThat(get("/api/public/playlists/nope").statusCode()).isEqualTo(404);
        assertThat(get("/api/public/playlists/bad%20id").statusCode()).isEqualTo(404);
    }

    @Test
    void manualSyncWithoutConfigurationIsRefused() throws Exception {
        assertThat(get("/api/admin/youtube/status").statusCode()).isEqualTo(401);
        String cookie = "ca_session=" + authenticateAdmin.execute(new GithubProfile(1001, "avuuna", null, null))
                .accessToken().token();

        HttpResponse<String> status = http.send(HttpRequest.newBuilder(uri("/api/admin/youtube/status"))
                .header("Cookie", cookie).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(status.body()).contains("\"configured\":false", "\"videoCount\":2");

        HttpResponse<String> sync = http.send(HttpRequest.newBuilder(uri("/api/admin/youtube/sync"))
                .header("Cookie", cookie).header("Origin", "http://front.test")
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(sync.statusCode()).isEqualTo(503);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}

package co.com.canalavuuna.integration;

import co.com.canalavuuna.MainApplication;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.usecase.admin.AuthenticateAdminUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Enlaces de punta a punta: panel (con sesion y origen permitido) y lista publica. Necesita Docker. */
@EnabledIf(value = "dockerAvailable", disabledReason = "Docker is not available")
@SpringBootTest(classes = MainApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "auth.jwt.secret=integration-test-secret-0123456789abcdef",
                "app.admin.allowed-github-ids=1001",
                "app.frontend-url=http://front.test",
                "app.cors.allowed-origins=http://front.test",
                "spring.security.oauth2.client.registration.github.client-id=test-client-id",
                "spring.security.oauth2.client.registration.github.client-secret=test-client-secret"
        })
class LinksIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    private static final String ORIGIN = "http://front.test";
    private static final Pattern ID = Pattern.compile("\"id\":\"([0-9a-f-]{36})\"");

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
    AuthenticateAdminUseCase authenticateAdmin;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();
    private String cookie;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from links.link");
        cookie = "ca_session=" + authenticateAdmin.execute(new GithubProfile(1001, "avuuna", null, null))
                .accessToken().token();
    }

    @Test
    void adminManagesLinksAndThePublicSeesOnlyVisibleOnes() throws Exception {
        String youtube = idOf(write("POST", "/api/admin/links",
                "{\"platform\":\"YOUTUBE\",\"label\":\"YouTube\",\"url\":\"https://youtube.com/@avuuna\",\"visible\":true}",
                201));
        String kick = idOf(write("POST", "/api/admin/links",
                "{\"platform\":\"KICK\",\"label\":\"Kick\",\"url\":\"https://kick.com/avuuna\",\"visible\":false}",
                201));

        HttpResponse<String> publicList = send(HttpRequest.newBuilder(uri("/api/public/links")).GET());
        assertThat(publicList.statusCode()).isEqualTo(200);
        assertThat(publicList.body()).contains(youtube).doesNotContain(kick).doesNotContain("\"visible\"");
        assertThat(publicList.headers().firstValue("Cache-Control").orElse("")).contains("max-age=60");

        write("PUT", "/api/admin/links/order", "{\"ids\":[\"" + kick + "\",\"" + youtube + "\"]}", 200);
        write("PUT", "/api/admin/links/" + kick,
                "{\"platform\":\"KICK\",\"label\":\"Kick\",\"url\":\"https://kick.com/avuuna\",\"visible\":true}",
                200);

        String body = send(HttpRequest.newBuilder(uri("/api/public/links")).GET()).body();
        assertThat(body.indexOf(kick)).isLessThan(body.indexOf(youtube)).isPositive();

        write("DELETE", "/api/admin/links/" + youtube, null, 200);
        assertThat(jdbc.queryForObject("select count(*) from links.link", Integer.class)).isEqualTo(1);
    }

    @Test
    void rejectsNonHttpsUrlsStaleOrdersAndUnknownIds() throws Exception {
        write("POST", "/api/admin/links",
                "{\"platform\":\"OTHER\",\"label\":\"x\",\"url\":\"javascript:alert(1)\",\"visible\":true}", 400);
        write("POST", "/api/admin/links",
                "{\"platform\":\"NOPE\",\"label\":\"x\",\"url\":\"https://example.com\",\"visible\":true}", 400);
        String id = idOf(write("POST", "/api/admin/links",
                "{\"platform\":\"GITHUB\",\"label\":\"GitHub\",\"url\":\"https://github.com/avuuna\",\"visible\":true}",
                201));
        write("PUT", "/api/admin/links/order", "{\"ids\":[]}", 409);
        write("DELETE", "/api/admin/links/00000000-0000-0000-0000-000000000000", null, 404);
        assertThat(id).isNotBlank();
    }

    @Test
    void adminEndpointsNeedSessionAndAllowedOrigin() throws Exception {
        assertThat(send(HttpRequest.newBuilder(uri("/api/admin/links")).GET()).statusCode()).isEqualTo(401);
        HttpResponse<String> foreign = send(HttpRequest.newBuilder(uri("/api/admin/links"))
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"platform\":\"X\",\"label\":\"X\",\"url\":\"https://x.com/a\",\"visible\":true}"))
                .header("Content-Type", "application/json")
                .header("Cookie", cookie)
                .header("Origin", "https://evil.example"));
        assertThat(foreign.statusCode()).isEqualTo(403);
    }

    private HttpResponse<String> write(String method, String path, String json, int expectedStatus)
            throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json))
                .header("Cookie", cookie)
                .header("Origin", ORIGIN);
        if (json != null) {
            request.header("Content-Type", "application/json");
        }
        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).as(method + " " + path + " -> " + response.body())
                .isEqualTo(expectedStatus);
        return response;
    }

    private static String idOf(HttpResponse<String> response) {
        Matcher matcher = ID.matcher(response.body());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}

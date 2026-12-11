package co.com.canalavuuna.integration;

import co.com.canalavuuna.MainApplication;
import co.com.canalavuuna.model.admin.AdminSession;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.usecase.admin.AuthenticateAdminUseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La API real en un puerto aleatorio contra un PostgreSQL desechable (Testcontainers) con las migraciones de Flyway.
 * Necesita Docker; sin el, la clase se omite.
 */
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
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdminSessionIntegrationTest {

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
    AuthenticateAdminUseCase authenticateAdmin;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    @Test
    void healthIsPublic() throws Exception {
        assertThat(send(get("/actuator/health")).statusCode()).isEqualTo(200);
    }

    @Test
    void adminRoutesNeedASession() throws Exception {
        assertThat(send(get("/api/admin/me")).statusCode()).isEqualTo(401);
    }

    @Test
    void sessionCookieGivesAccessToTheProfile() throws Exception {
        AdminSession session = authenticateAdmin.execute(new GithubProfile(1001, "avuuna", "Avuuna", null));

        HttpResponse<String> response = send(get("/api/admin/me")
                .header("Cookie", "ca_session=" + session.accessToken().token())
                .header("Accept-Language", "es"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"githubLogin\":\"avuuna\"", "Administrador consultado");
        assertThat(jdbc.queryForObject("select count(*) from identity.admin_user where github_id = 1001",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void writesFromAnotherOriginAreRejected() throws Exception {
        AdminSession session = authenticateAdmin.execute(new GithubProfile(1001, "avuuna", null, null));

        HttpResponse<String> response = send(HttpRequest.newBuilder(uri("/api/admin/logout"))
                .POST(HttpRequest.BodyPublishers.noBody())
                .header("Cookie", "ca_session=" + session.accessToken().token())
                .header("Origin", "https://evil.example"));

        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void logoutClearsTheCookieEvenWithoutSession() throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder(uri("/api/admin/logout"))
                .POST(HttpRequest.BodyPublishers.noBody())
                .header("Origin", "http://front.test"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().allValues("Set-Cookie"))
                .anyMatch(c -> c.startsWith("ca_session=;") && c.contains("Max-Age=0") && c.contains("HttpOnly"));
    }

    @Test
    void loginStartsAtGithubWithoutScopes() throws Exception {
        HttpResponse<String> response = send(get("/oauth2/authorization/github"));

        assertThat(response.statusCode()).isEqualTo(302);
        String location = response.headers().firstValue("Location").orElseThrow();
        assertThat(location).startsWith("https://github.com/login/oauth/authorize")
                .contains("client_id=test-client-id")
                .contains("redirect_uri=http://localhost:8080/login/oauth2/code/github")
                .doesNotContain("scope=");
    }

    @Test
    void unknownRoutesAreNotServed() throws Exception {
        assertThat(send(get("/anything")).statusCode()).isIn(401, 403);
    }

    private HttpRequest.Builder get(String path) {
        return HttpRequest.newBuilder(uri(path)).GET();
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}

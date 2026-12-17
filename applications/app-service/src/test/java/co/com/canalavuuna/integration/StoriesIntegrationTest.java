package co.com.canalavuuna.integration;

import co.com.canalavuuna.MainApplication;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.model.story.Chapter;
import co.com.canalavuuna.model.story.ChapterDraft;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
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
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Relatos de punta a punta: libros, capitulos, contenido JSON, programacion y lectura publica. Necesita Docker. */
@EnabledIf(value = "dockerAvailable", disabledReason = "Docker is not available")
@SpringBootTest(classes = MainApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "auth.jwt.secret=integration-test-secret-0123456789abcdef",
                "app.admin.allowed-github-ids=1001",
                "app.frontend-url=http://front.test",
                "app.discord.announcements-enabled=false",
                "app.cors.allowed-origins=http://front.test",
                "spring.security.oauth2.client.registration.github.client-id=test-client-id",
                "spring.security.oauth2.client.registration.github.client-secret=test-client-secret"
        })
class StoriesIntegrationTest {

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

    @Autowired
    ChapterRepository chapterRepository;

    private final HttpClient http = HttpClient.newHttpClient();
    private String cookie;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from stories.chapter");
        jdbc.update("delete from stories.book");
        jdbc.update("delete from stories.story");
        cookie = "ca_session=" + authenticateAdmin.execute(new GithubProfile(1001, "avuuna", null, null))
                .accessToken().token();
    }

    private static final String DOC = "{\"type\":\"doc\",\"content\":[{\"type\":\"paragraph\",\"content\":"
            + "[{\"type\":\"text\",\"text\":\"Avuuna abrio los ojos\",\"marks\":[{\"type\":\"bold\"}]}]}]}";

    @Test
    void draftScheduledAndPublishedChaptersAreVisibleOnlyWhenDue() throws Exception {
        String story = idOf(write("POST", "/api/admin/stories", "{\"title\":\"Saga\",\"slug\":\"saga\"}", 201));
        String book = idOf(write("POST", "/api/admin/stories/" + story + "/books",
                "{\"kind\":\"PROLOGUE\",\"title\":\"Prologo\",\"slug\":\"prologo\"}", 201));
        write("POST", "/api/admin/stories/" + story + "/books",
                "{\"kind\":\"PROLOGUE\",\"title\":\"Otro\",\"slug\":\"otro\"}", 409);
        HttpResponse<String> created = write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"El despertar\",\"slug\":\"el-despertar\",\"content\":" + DOC + "}", 201);
        String chapter = idOf(created);
        assertThat(created.body()).contains("\"status\":\"DRAFT\"").contains("\"wordCount\":4")
                .contains("\"content\":{\"type\":\"doc\"");

        assertThat(send(HttpRequest.newBuilder(uri("/api/public/stories")).GET()).body()).contains("\"data\":[]");
        assertThat(send(HttpRequest.newBuilder(uri("/api/public/stories/saga/prologo/el-despertar")).GET()).statusCode())
                .isEqualTo(404);

        String future = java.time.Instant.now().plus(java.time.Duration.ofDays(3)).toString();
        assertThat(write("PUT", "/api/admin/chapters/" + chapter + "/publication",
                "{\"mode\":\"SCHEDULE\",\"publishAt\":\"" + future + "\"}", 200).body())
                .contains("\"status\":\"SCHEDULED\"");
        assertThat(send(HttpRequest.newBuilder(uri("/api/public/stories/saga/prologo/el-despertar")).GET()).statusCode())
                .isEqualTo(404);

        // Simula que llego la hora: la visibilidad depende solo de la fecha guardada.
        jdbc.update("update stories.chapter set publish_at = now() - interval '1 minute' where id = ?::uuid", chapter);
        HttpResponse<String> reading = send(HttpRequest.newBuilder(uri("/api/public/stories/saga/prologo/el-despertar"))
                .GET());
        assertThat(reading.statusCode()).isEqualTo(200);
        assertThat(reading.body()).contains("Avuuna abrio los ojos").doesNotContain(chapter)
                .contains("\"content\":{\"type\":\"doc\"");
        assertThat(reading.headers().firstValue("Cache-Control").orElse("")).contains("max-age=60");
    }

    @Test
    void rejectsUnsafeContentStaleVersionsAndNonEmptyBookDeletion() throws Exception {
        String story = idOf(write("POST", "/api/admin/stories", "{\"title\":\"Saga\",\"slug\":\"saga\"}", 201));
        String book = idOf(write("POST", "/api/admin/stories/" + story + "/books",
                "{\"kind\":\"BOOK\",\"title\":\"Libro I\",\"slug\":\"libro-1\"}", 201));
        write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"X\",\"slug\":\"x\",\"content\":{\"type\":\"doc\",\"content\":"
                        + "[{\"type\":\"image\",\"attrs\":{\"src\":\"https://evil\"}}]}}", 400);
        String chapter = idOf(write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"Uno\",\"slug\":\"uno\",\"content\":" + DOC + "}", 201));
        write("PUT", "/api/admin/chapters/" + chapter,
                "{\"title\":\"Uno\",\"slug\":\"uno\",\"content\":" + DOC + ",\"version\":1}", 200);
        write("PUT", "/api/admin/chapters/" + chapter,
                "{\"title\":\"Viejo\",\"slug\":\"uno\",\"content\":" + DOC + ",\"version\":1}", 409);
        write("PUT", "/api/admin/chapters/" + chapter + "/publication",
                "{\"mode\":\"SCHEDULE\",\"publishAt\":\"2020-01-01T00:00:00Z\"}", 400);
        write("DELETE", "/api/admin/books/" + book, null, 409);
        write("DELETE", "/api/admin/chapters/" + chapter, null, 200);
        write("DELETE", "/api/admin/books/" + book, null, 200);
        write("DELETE", "/api/admin/stories/" + story, null, 200);
    }

    @Test
    void publishedChaptersArePendingAnnouncementUntilMarked() throws Exception {
        String story = idOf(write("POST", "/api/admin/stories", "{\"title\":\"Saga\",\"slug\":\"saga\"}", 201));
        String book = idOf(write("POST", "/api/admin/stories/" + story + "/books",
                "{\"kind\":\"BOOK\",\"title\":\"Uno\",\"slug\":\"uno\"}", 201));
        String now = idOf(write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"Ahora\",\"slug\":\"ahora\",\"content\":" + DOC + "}", 201));
        String later = idOf(write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"Luego\",\"slug\":\"luego\",\"content\":" + DOC + "}", 201));
        write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"Borrador\",\"slug\":\"borrador\",\"content\":" + DOC + "}", 201);
        write("PUT", "/api/admin/chapters/" + now + "/publication", "{\"mode\":\"NOW\"}", 200);
        String future = Instant.now().plus(Duration.ofDays(1)).toString();
        write("PUT", "/api/admin/chapters/" + later + "/publication",
                "{\"mode\":\"SCHEDULE\",\"publishAt\":\"" + future + "\"}", 200);

        assertThat(chapterRepository.findUnannounced(Instant.now(), 5)).extracting(ChapterSummary::slug)
                .containsExactly("ahora");
        assertThat(chapterRepository.findUnannounced(Instant.now().plus(Duration.ofDays(2)), 5))
                .extracting(ChapterSummary::slug).containsExactly("ahora", "luego");

        chapterRepository.markAnnounced(UUID.fromString(now), Instant.now());
        // Editar el capitulo despues conserva la marca.
        write("PUT", "/api/admin/chapters/" + now,
                "{\"title\":\"Ahora 2\",\"slug\":\"ahora\",\"content\":" + DOC + ",\"version\":1}", 200);

        assertThat(chapterRepository.findUnannounced(Instant.now(), 5)).isEmpty();
        assertThat(jdbc.queryForObject("select announced_at is not null from stories.chapter where id = ?::uuid",
                Boolean.class, now)).isTrue();
    }

    @Test
    void staleCopiesNeverOverwriteTextPublicationPositionOrAnnouncement() throws Exception {
        String story = idOf(write("POST", "/api/admin/stories", "{\"title\":\"Saga\",\"slug\":\"saga\"}", 201));
        String book = idOf(write("POST", "/api/admin/stories/" + story + "/books",
                "{\"kind\":\"BOOK\",\"title\":\"Uno\",\"slug\":\"uno\"}", 201));
        UUID id = UUID.fromString(idOf(write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"Uno\",\"slug\":\"uno\",\"content\":" + DOC + "}", 201)));
        Chapter stale = chapterRepository.findById(id).orElseThrow();

        // Despues de leerlo: otra peticion lo publica, lo anuncia y lo mueve.
        write("PUT", "/api/admin/chapters/" + id + "/publication", "{\"mode\":\"NOW\"}", 200);
        chapterRepository.markAnnounced(id, Instant.now());
        jdbc.update("update stories.chapter set position = 5 where id = ?", id);
        Instant publishedAt = chapterRepository.findById(id).orElseThrow().getPublishAt();

        // Guardar el texto con la copia vieja no toca la publicacion, el anuncio ni la posicion.
        stale.edit(new ChapterDraft("Uno 2", "uno", DOC, 4), 1, Instant.now());
        assertThat(chapterRepository.saveText(stale, 1)).isTrue();
        Chapter current = chapterRepository.findById(id).orElseThrow();
        assertThat(current.getTitle()).isEqualTo("Uno 2");
        assertThat(current.getVersion()).isEqualTo(2);
        assertThat(current.getPublishAt()).isEqualTo(publishedAt);
        assertThat(current.getPosition()).isEqualTo(5);
        assertThat(jdbc.queryForObject("select announced_at is not null from stories.chapter where id = ?",
                Boolean.class, id)).isTrue();

        // Una version vieja no se guarda; tampoco un texto vacio en un capitulo publicado.
        assertThat(chapterRepository.saveText(stale, 1)).isFalse();
        Chapter emptied = chapterRepository.findById(id).orElseThrow();
        emptied.unpublish(Instant.now());
        emptied.edit(new ChapterDraft("Vacio", "uno", DOC, 0), 2, Instant.now());
        assertThat(chapterRepository.saveText(emptied, 2)).isFalse();

        // Cambiar la publicacion con una copia vieja (que aun lo cree borrador) no se aplica ni toca el texto.
        Chapter staleDraft = chapterRepository.findById(id).orElseThrow();
        Instant previous = staleDraft.getPublishAt();
        staleDraft.unpublish(Instant.now());
        assertThat(chapterRepository.savePublication(staleDraft, null)).isFalse();
        assertThat(chapterRepository.savePublication(staleDraft, previous)).isTrue();
        current = chapterRepository.findById(id).orElseThrow();
        assertThat(current.getPublishAt()).isNull();
        assertThat(current.getTitle()).isEqualTo("Uno 2");
        assertThat(current.getVersion()).isEqualTo(2);
        assertThat(current.getPosition()).isEqualTo(5);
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

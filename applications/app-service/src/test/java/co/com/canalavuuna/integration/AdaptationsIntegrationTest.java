package co.com.canalavuuna.integration;

import co.com.canalavuuna.MainApplication;
import co.com.canalavuuna.model.adaptation.AiCompletion;
import co.com.canalavuuna.model.adaptation.AiPrompt;
import co.com.canalavuuna.model.adaptation.gateways.AiProvider;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.usecase.admin.AuthenticateAdminUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Adaptaciones de punta a punta (migracion, consultas, API y lectura publica) con un proveedor de IA simulado: nunca
 * se llama a OpenAI. Necesita Docker.
 */
@EnabledIf(value = "dockerAvailable", disabledReason = "Docker is not available")
@SpringBootTest(classes = {MainApplication.class, AdaptationsIntegrationTest.FakeAiConfig.class},
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "auth.jwt.secret=integration-test-secret-0123456789abcdef",
                "app.admin.allowed-github-ids=1001",
                "app.frontend-url=http://front.test",
                "app.discord.announcements-enabled=false",
                "app.cors.allowed-origins=http://front.test",
                "spring.security.oauth2.client.registration.github.client-id=test-client-id",
                "spring.security.oauth2.client.registration.github.client-secret=test-client-secret",
                "app.adaptation.input-price-per-million=2",
                "app.adaptation.output-price-per-million=8",
                "app.adaptation.retry-backoff=PT0S"
        })
class AdaptationsIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    private static final String ORIGIN = "http://front.test";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    static final AtomicInteger CALLS = new AtomicInteger();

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

    /** "Traduce" anteponiendo "EN " a cada fragmento, con el formato JSON que pide el prompt. */
    @TestConfiguration
    static class FakeAiConfig {
        @Bean
        @Primary
        AiProvider fakeAiProvider() {
            return new AiProvider() {
                public String name() { return "fake"; }
                public String model() { return "gpt-fake"; }
                public boolean isConfigured() { return true; }
                public AiCompletion complete(AiPrompt prompt) {
                    CALLS.incrementAndGet();
                    JsonNode batch = JSON.readTree(prompt.user());
                    ObjectNode answer = JSON.createObjectNode();
                    if (!batch.has("units")) {
                        // Titulo y descripcion de un relato o libro
                        answer.put("title", "EN " + batch.path("title").asString());
                        answer.put("description", batch.has("description")
                                ? "EN " + batch.path("description").asString() : null);
                        return new AiCompletion(JSON.writeValueAsString(answer), 100, 20, "gpt-fake-2026");
                    }
                    if (batch.has("chapterTitle")) {
                        answer.put("title", "EN " + batch.path("chapterTitle").asString());
                    }
                    ArrayNode units = answer.putArray("units");
                    for (JsonNode unit : batch.path("units")) {
                        units.addObject().put("id", unit.path("id").asString())
                                .put("text", "EN " + unit.path("text").asString());
                    }
                    return new AiCompletion(JSON.writeValueAsString(answer), 1000, 500, "gpt-fake-2026");
                }
            };
        }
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
        jdbc.update("delete from adaptation.metadata_generation");
        jdbc.update("delete from adaptation.metadata_adaptation");
        jdbc.update("delete from adaptation.generation");
        jdbc.update("delete from adaptation.revision");
        jdbc.update("delete from adaptation.chapter_adaptation");
        jdbc.update("delete from stories.chapter");
        jdbc.update("delete from stories.book");
        jdbc.update("delete from stories.story");
        CALLS.set(0);
        cookie = "ca_session=" + authenticateAdmin.execute(new GithubProfile(1001, "avuuna", null, null))
                .accessToken().token();
    }

    private static String doc(String... paragraphs) {
        StringBuilder out = new StringBuilder("{\"type\":\"doc\",\"content\":[");
        for (int i = 0; i < paragraphs.length; i++) {
            out.append(i == 0 ? "" : ",").append("{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"")
                    .append(paragraphs[i]).append("\"}]}");
        }
        return out.append("]}").toString();
    }

    @Test
    void fullFlowFromRequestToPublicEnglishReading() throws Exception {
        String story = data(write("POST", "/api/admin/stories", "{\"title\":\"Saga\",\"slug\":\"saga\"}", 201))
                .path("id").asString();
        String book = data(write("POST", "/api/admin/stories/" + story + "/books",
                "{\"kind\":\"BOOK\",\"title\":\"Libro\",\"slug\":\"libro\"}", 201)).path("id").asString();
        String chapter = data(write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"El viaje\",\"slug\":\"el-viaje\",\"content\":"
                        + doc("Hola mundo", "La Legión Ardiente llegó") + "}", 201)).path("id").asString();
        write("PUT", "/api/admin/chapters/" + chapter + "/publication", "{\"mode\":\"NOW\"}", 200);

        assertThat(data(write("GET", "/api/admin/adaptations/settings", null, 200)).path("configured").asBoolean())
                .isTrue();
        // Idioma no admitido
        write("POST", "/api/admin/chapters/" + chapter + "/adaptations", "{\"locale\":\"fr\"}", 400);

        // Pedir: 202 con la generacion en cola; se ejecuta en segundo plano
        JsonNode queued = data(write("POST", "/api/admin/chapters/" + chapter + "/adaptations",
                "{\"locale\":\"en\"}", 202));
        JsonNode generation = waitFor(queued.path("id").asString());
        assertThat(generation.path("status").asString()).isEqualTo("SUCCEEDED");
        assertThat(generation.path("model").asString()).isEqualTo("gpt-fake-2026");
        assertThat(generation.path("inputTokens").asInt()).isEqualTo(1000);
        assertThat(generation.path("outputTokens").asInt()).isEqualTo(500);
        assertThat(generation.path("estimatedCost").decimalValue()).isEqualByComparingTo("0.006");
        assertThat(generation.path("sourceWords").asInt()).isEqualTo(6);

        String adaptation = generation.path("adaptationId").asString();
        JsonNode overview = data(write("GET", "/api/admin/adaptations/" + adaptation, null, 200));
        assertThat(overview.path("status").asString()).isEqualTo("PENDING_REVIEW");
        String revisionId = overview.path("pending").get(0).path("id").asString();

        // El español no se toca
        assertThat(data(write("GET", "/api/admin/adaptations/" + adaptation + "/source", null, 200)).toString())
                .contains("Hola mundo").doesNotContain("EN ");

        // Edicion editorial (contenido validado como el de un capitulo) y conflicto con una version vieja
        JsonNode revision = data(write("GET", "/api/admin/adaptation-revisions/" + revisionId, null, 200));
        assertThat(revision.path("content").toString()).contains("EN Hola mundo");
        assertThat(revision.path("revision").path("title").asString()).isEqualTo("EN El viaje");
        int editVersion = revision.path("revision").path("editVersion").asInt();
        write("PUT", "/api/admin/adaptation-revisions/" + revisionId,
                "{\"title\":\"X\",\"content\":{\"type\":\"doc\",\"content\":[{\"type\":\"image\",\"attrs\":"
                        + "{\"src\":\"https://evil\"}}]},\"editVersion\":" + editVersion + "}", 400);
        JsonNode edited = data(write("PUT", "/api/admin/adaptation-revisions/" + revisionId,
                "{\"title\":\"The journey\",\"content\":" + doc("Hello world", "The Burning Legion arrived")
                        + ",\"editVersion\":" + editVersion + "}", 200));
        write("PUT", "/api/admin/adaptation-revisions/" + revisionId,
                "{\"title\":\"Old\",\"content\":" + doc("x") + ",\"editVersion\":" + editVersion + "}", 409);
        int newEdit = edited.path("revision").path("editVersion").asInt();

        // Aprobar no publica
        int lock = overview.path("lockVersion").asInt();
        JsonNode approved = data(write("POST", "/api/admin/adaptation-revisions/" + revisionId + "/approve",
                "{\"editVersion\":" + newEdit + ",\"lockVersion\":" + lock + "}", 200));
        assertThat(approved.path("status").asString()).isEqualTo("APPROVED");
        // Sin adaptacion publicada, el ingles pedido cae al original español
        JsonNode fallback = data(write("GET", "/api/public/stories/saga/libro/el-viaje?locale=en", null, 200));
        assertThat(fallback.path("locale").asString()).isEqualTo("es");
        assertThat(fallback.path("title").asString()).isEqualTo("El viaje");

        JsonNode published = data(write("POST", "/api/admin/adaptations/" + adaptation + "/publish",
                "{\"lockVersion\":" + approved.path("lockVersion").asInt() + "}", 200));
        assertThat(published.path("status").asString()).isEqualTo("PUBLISHED");

        JsonNode english = data(write("GET", "/api/public/stories/saga/libro/el-viaje?locale=en", null, 200));
        assertThat(english.path("locale").asString()).isEqualTo("en");
        assertThat(english.path("title").asString()).isEqualTo("The journey");
        assertThat(english.path("content").toString()).contains("The Burning Legion arrived");
        assertThat(english.path("adaptation").path("outdated").asBoolean()).isFalse();
        JsonNode spanish = data(write("GET", "/api/public/stories/saga/libro/el-viaje", null, 200));
        assertThat(spanish.path("locale").asString()).isEqualTo("es");
        assertThat(spanish.path("content").toString()).contains("Hola mundo");
        assertThat(spanish.path("availableLocales").toString()).isEqualTo("[\"es\",\"en\"]");

        // El español cambia: el inglés publicado sigue, marcado como desactualizado
        JsonNode source = data(write("GET", "/api/admin/adaptations/" + adaptation + "/source", null, 200));
        write("PUT", "/api/admin/chapters/" + chapter, "{\"title\":\"El viaje\",\"slug\":\"el-viaje\",\"content\":"
                + doc("Hola mundo", "La Legión Ardiente cayó") + ",\"version\":" + source.path("version").asInt()
                + "}", 200);
        english = data(write("GET", "/api/public/stories/saga/libro/el-viaje?locale=en", null, 200));
        assertThat(english.path("content").toString()).contains("The Burning Legion arrived");
        assertThat(english.path("adaptation").path("outdated").asBoolean()).isTrue();
        assertThat(data(write("GET", "/api/admin/adaptations/" + adaptation, null, 200)).path("status").asString())
                .isEqualTo("OUTDATED");

        // Regenerar: reutiliza el parrafo sin cambios (la correccion editorial) y solo envia el nuevo
        CALLS.set(0);
        JsonNode again = waitFor(data(write("POST", "/api/admin/adaptations/" + adaptation + "/generations",
                "{}", 202)).path("id").asString());
        assertThat(again.path("segmentsReused").asInt()).isEqualTo(1);
        assertThat(CALLS.get()).isEqualTo(1);
        JsonNode proposal = data(write("GET", "/api/admin/adaptation-revisions/"
                + again.path("revisionId").asString(), null, 200));
        assertThat(proposal.path("content").toString()).contains("Hello world").contains("EN La Legión Ardiente cayó");
        assertThat(proposal.path("revision").path("title").asString()).isEqualTo("The journey");

        // Historial, generaciones y costes
        assertThat(data(write("GET", "/api/admin/adaptations/" + adaptation + "/revisions", null, 200))).hasSize(2);
        assertThat(data(write("GET", "/api/admin/adaptations/" + adaptation + "/generations", null, 200))).hasSize(2);
        JsonNode costs = data(write("GET", "/api/admin/stories/" + story + "/adaptation-costs?locale=en", null, 200));
        assertThat(costs.path("totalGenerations").asInt()).isEqualTo(2);
        assertThat(costs.path("inputTokens").asLong()).isEqualTo(2000);
        assertThat(costs.path("models").toString()).contains("gpt-fake-2026");

        // Despublicar
        int currentLock = data(write("GET", "/api/admin/adaptations/" + adaptation, null, 200)).path("lockVersion")
                .asInt();
        write("POST", "/api/admin/adaptations/" + adaptation + "/unpublish", "{\"lockVersion\":" + currentLock + "}",
                200);
        assertThat(data(write("GET", "/api/public/stories/saga/libro/el-viaje?locale=en", null, 200))
                .path("locale").asString()).isEqualTo("es");
    }

    @Test
    void storyAndBookTitlesAreTranslatedOnlyOncePublished() throws Exception {
        String story = data(write("POST", "/api/admin/stories",
                "{\"title\":\"Las cenizas\",\"slug\":\"saga\",\"description\":\"Una saga\"}", 201))
                .path("id").asString();
        String book = data(write("POST", "/api/admin/stories/" + story + "/books",
                "{\"kind\":\"BOOK\",\"title\":\"Una hija\",\"slug\":\"libro\"}", 201)).path("id").asString();
        String chapter = data(write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"El viaje\",\"slug\":\"el-viaje\",\"content\":" + doc("Hola mundo") + "}", 201))
                .path("id").asString();
        write("PUT", "/api/admin/chapters/" + chapter + "/publication", "{\"mode\":\"NOW\"}", 200);

        // Panel: relato y libro, sin traducir
        JsonNode items = data(write("GET", "/api/admin/stories/" + story + "/title-adaptations?locale=en", null,
                200));
        assertThat(items).hasSize(2);
        assertThat(items.get(0).path("kind").asString()).isEqualTo("STORY");
        assertThat(items.get(1).path("source").path("title").asString()).isEqualTo("Una hija");

        // La IA propone (con coste registrado), pero el publico sigue viendo el español
        JsonNode proposed = data(write("POST", "/api/admin/title-adaptations/story/" + story + "/en/generate", null,
                200));
        assertThat(proposed.path("proposal").path("title").asString()).isEqualTo("EN Las cenizas");
        assertThat(proposed.path("proposal").path("description").asString()).isEqualTo("EN Una saga");
        assertThat(proposed.path("proposalOrigin").asString()).isEqualTo("AI");
        JsonNode list = data(write("GET", "/api/public/stories?locale=en", null, 200));
        assertThat(list.get(0).path("title").asString()).isEqualTo("Las cenizas");
        assertThat(list.get(0).path("locale").asString()).isEqualTo("es");

        // Corregir a mano y publicar
        int lock = proposed.path("lockVersion").asInt();
        JsonNode edited = data(write("PUT", "/api/admin/title-adaptations/story/" + story + "/en/proposal",
                "{\"title\":\"The Ashes\",\"description\":\"A saga\",\"lockVersion\":" + lock + "}", 200));
        write("PUT", "/api/admin/title-adaptations/story/" + story + "/en/proposal",
                "{\"title\":\"Old\",\"lockVersion\":" + lock + "}", 409);
        write("POST", "/api/admin/title-adaptations/story/" + story + "/en/publish",
                "{\"lockVersion\":" + edited.path("lockVersion").asInt() + "}", 200);

        list = data(write("GET", "/api/public/stories?locale=en", null, 200));
        assertThat(list.get(0).path("title").asString()).isEqualTo("The Ashes");
        assertThat(list.get(0).path("description").asString()).isEqualTo("A saga");
        assertThat(list.get(0).path("locale").asString()).isEqualTo("en");
        assertThat(data(write("GET", "/api/public/stories", null, 200)).get(0).path("title").asString())
                .isEqualTo("Las cenizas");

        // Detalle: relato traducido; libro y capitulo sin traducir caen al español
        JsonNode detail = data(write("GET", "/api/public/stories/saga?locale=en", null, 200));
        assertThat(detail.path("title").asString()).isEqualTo("The Ashes");
        assertThat(detail.path("books").get(0).path("title").asString()).isEqualTo("Una hija");
        assertThat(detail.path("books").get(0).path("locale").asString()).isEqualTo("es");
        assertThat(detail.path("books").get(0).path("chapters").get(0).path("locale").asString()).isEqualTo("es");
        JsonNode reading = data(write("GET", "/api/public/stories/saga/libro/el-viaje?locale=en", null, 200));
        assertThat(reading.path("story").path("title").asString()).isEqualTo("The Ashes");
        assertThat(reading.path("locale").asString()).isEqualTo("es");

        // Coste registrado
        items = data(write("GET", "/api/admin/stories/" + story + "/title-adaptations?locale=en", null, 200));
        JsonNode generation = items.get(0).path("generations").get(0);
        assertThat(generation.path("model").asString()).isEqualTo("gpt-fake-2026");
        assertThat(generation.path("inputTokens").asInt()).isEqualTo(100);
        assertThat(generation.path("estimatedCost").decimalValue()).isPositive();
        assertThat(items.get(0).path("published").path("title").asString()).isEqualTo("The Ashes");
        assertThat(items.get(0).path("publishedOutdated").asBoolean()).isFalse();

        // Historial de IA: la generacion del titulo, con su coste; filtros y fechas invalidas
        JsonNode history = data(write("GET", "/api/admin/adaptation-history", null, 200));
        assertThat(history.path("generations").asInt()).isEqualTo(1);
        assertThat(history.path("entries").get(0).path("kind").asString()).isEqualTo("STORY");
        assertThat(history.path("entries").get(0).path("title").asString()).isEqualTo("Las cenizas");
        assertThat(history.path("models").toString()).contains("gpt-fake-2026");
        assertThat(data(write("GET", "/api/admin/adaptation-history?status=FAILED", null, 200))
                .path("generations").asInt()).isZero();
        write("GET", "/api/admin/adaptation-history?from=yesterday", null, 400);
        write("GET", "/api/admin/adaptation-history?status=LOST", null, 400);

        // Compartir y mapa del sitio en ingles
        HttpResponse<String> share = http.send(HttpRequest.newBuilder(uri("/share/saga?lang=en")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(share.body()).contains("<html lang=\"en\">").contains("The Ashes")
                .contains("hreflang=\"en\" href=\"http://front.test/relatos/saga?lang=en\"");
        HttpResponse<String> sitemap = http.send(HttpRequest.newBuilder(uri("/sitemap.xml")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(sitemap.body()).contains("<loc>http://front.test/relatos/saga?lang=en</loc>")
                .doesNotContain("<loc>http://front.test/relatos/saga/libro/el-viaje?lang=en</loc>");

        // Retirar: vuelve el español; publicar sin propuesta, tipo desconocido o sin sesion, rechazados
        int published = data(write("GET", "/api/admin/stories/" + story + "/title-adaptations?locale=en", null, 200))
                .get(0).path("lockVersion").asInt();
        write("POST", "/api/admin/title-adaptations/story/" + story + "/en/publish",
                "{\"lockVersion\":" + published + "}", 409);
        write("POST", "/api/admin/title-adaptations/story/" + story + "/en/unpublish",
                "{\"lockVersion\":" + published + "}", 200);
        assertThat(data(write("GET", "/api/public/stories?locale=en", null, 200)).get(0).path("title").asString())
                .isEqualTo("Las cenizas");
        write("POST", "/api/admin/title-adaptations/planet/" + story + "/en/generate", null, 400);
        HttpResponse<String> anonymous = http.send(HttpRequest.newBuilder(
                uri("/api/admin/stories/" + story + "/title-adaptations")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(anonymous.statusCode()).isIn(401, 403);
    }

    @Test
    void glossaryAndStyleGuideAreEditableAndProtected() throws Exception {
        JsonNode terms = data(write("GET", "/api/admin/adaptation-glossary?locale=en", null, 200));
        assertThat(terms.toString()).contains("Legión Ardiente");
        String created = data(write("POST", "/api/admin/adaptation-glossary", "{\"locale\":\"en\","
                + "\"sourceTerm\":\"Vindicador\",\"targetTerm\":\"Vindicator\",\"treatment\":\"OFFICIAL\"}", 200))
                .path("id").asString();
        write("POST", "/api/admin/adaptation-glossary", "{\"locale\":\"en\",\"sourceTerm\":\"vindicador\","
                + "\"targetTerm\":\"x\",\"treatment\":\"OFFICIAL\"}", 409);
        write("PUT", "/api/admin/adaptation-glossary/" + created, "{\"sourceTerm\":\"Vindicador\","
                + "\"targetTerm\":\"Vindicator\",\"treatment\":\"KEEP\"}", 200);
        write("DELETE", "/api/admin/adaptation-glossary/" + created, null, 200);

        JsonNode guide = data(write("GET", "/api/admin/adaptation-style-guides/en", null, 200));
        int version = guide.path("version").asInt();
        JsonNode saved = data(write("PUT", "/api/admin/adaptation-style-guides/en",
                "{\"tone\":\"Epic and intimate\",\"version\":" + version + "}", 200));
        assertThat(saved.path("version").asInt()).isEqualTo(version + 1);
        assertThat(saved.path("tone").asString()).isEqualTo("Epic and intimate");
        write("PUT", "/api/admin/adaptation-style-guides/en", "{\"tone\":\"Old\",\"version\":" + version + "}", 409);

        // Sin sesion de administrador no hay acceso
        HttpResponse<String> anonymous = http.send(HttpRequest.newBuilder(uri("/api/admin/adaptation-glossary"))
                .GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(anonymous.statusCode()).isIn(401, 403);
    }

    private JsonNode waitFor(String generationId) throws Exception {
        for (int i = 0; i < 100; i++) {
            JsonNode g = data(write("GET", "/api/admin/adaptation-generations/" + generationId, null, 200));
            String status = g.path("status").asString();
            if (status.equals("SUCCEEDED") || status.equals("FAILED")) {
                return g;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("generation did not finish");
    }

    private static JsonNode data(HttpResponse<String> response) {
        return JSON.readTree(response.body()).path("data");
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
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(method + " " + path + " -> " + response.body())
                .isEqualTo(expectedStatus);
        return response;
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}

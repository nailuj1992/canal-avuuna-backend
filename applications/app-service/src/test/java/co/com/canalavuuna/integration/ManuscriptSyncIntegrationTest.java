package co.com.canalavuuna.integration;

import co.com.canalavuuna.MainApplication;
import co.com.canalavuuna.api.rest.story.TiptapDocument;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.model.image.gateways.ImageStorage;
import co.com.canalavuuna.model.story.ChapterSummary;
import co.com.canalavuuna.model.story.gateways.ChapterRepository;
import co.com.canalavuuna.model.sync.BlockType;
import co.com.canalavuuna.model.sync.ManuscriptBlock;
import co.com.canalavuuna.model.sync.ManuscriptRun;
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

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sincronizacion de un documento de punta a punta: subida por partes, imagenes, analisis, decisiones y aplicacion.
 * Comprueba que nunca se borra nada, que no se toca la publicacion ni los anuncios, y que un cambio hecho desde el
 * panel entre el analisis y la aplicacion impide aplicar. Necesita Docker.
 */
@EnabledIf(value = "dockerAvailable", disabledReason = "Docker is not available")
@SpringBootTest(classes = {MainApplication.class, ManuscriptSyncIntegrationTest.Storage.class},
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "auth.jwt.secret=integration-test-secret-0123456789abcdef",
                "app.admin.allowed-github-ids=1001",
                "app.frontend-url=http://front.test",
                "app.discord.announcements-enabled=false",
                "app.cors.allowed-origins=http://front.test",
                "spring.security.oauth2.client.registration.github.client-id=test-client-id",
                "spring.security.oauth2.client.registration.github.client-secret=test-client-secret",
                "spring.main.allow-bean-definition-overriding=true"
        })
class ManuscriptSyncIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    private static final String ORIGIN = "http://front.test";
    private static final String PREFIX = "https://cdn.test/storage/v1/object/public/story-images/";
    private static final Pattern ID = Pattern.compile("\"id\":\"([0-9a-f-]{36})\"");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Map<String, byte[]> STORED = new ConcurrentHashMap<>();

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

    /** Almacenamiento en memoria: nunca reemplaza un archivo. */
    @TestConfiguration
    static class Storage {
        @Bean
        @Primary
        ImageStorage memoryImageStorage() {
            return new ImageStorage() {
                @Override
                public boolean isConfigured() {
                    return true;
                }

                @Override
                public String publicUrlPrefix() {
                    return PREFIX;
                }

                @Override
                public String store(String path, byte[] content, String contentType) {
                    if (STORED.putIfAbsent(path, content) != null) {
                        throw new IllegalStateException("exists");
                    }
                    return PREFIX + path;
                }

                @Override
                public String storeIfAbsent(String path, byte[] content, String contentType) {
                    STORED.putIfAbsent(path, content);
                    return PREFIX + path;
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

    @Autowired
    ChapterRepository chapterRepository;

    private final HttpClient http = HttpClient.newHttpClient();
    private String cookie;

    private final String t1 = words(1, 400);
    private final String t2 = words(2, 500);
    private final String t3 = words(3, 300);

    @BeforeEach
    void setUp() {
        jdbc.update("delete from sync.session");
        jdbc.update("delete from stories.chapter");
        jdbc.update("delete from stories.book");
        jdbc.update("delete from stories.story");
        jdbc.update("delete from stories.image");
        STORED.clear();
        cookie = "ca_session=" + authenticateAdmin.execute(new GithubProfile(1001, "avuuna", null, null))
                .accessToken().token();
    }

    // -------------------------------------------------------------------------------------------- escenario base

    private String story;
    private String book;
    private String uno;
    private String dos;

    /** Relato con un libro y dos capitulos: "Uno" publicado y anunciado, "Dos" programado. */
    private void existingStory() throws Exception {
        story = idOf(write("POST", "/api/admin/stories", "{\"title\":\"Saga\",\"slug\":\"saga\"}", 201));
        book = idOf(write("POST", "/api/admin/stories/" + story + "/books",
                "{\"kind\":\"BOOK\",\"title\":\"El despertar\",\"slug\":\"el-despertar\"}", 201));
        uno = idOf(write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"Uno\",\"slug\":\"uno\",\"content\":" + doc(t1) + "}", 201));
        dos = idOf(write("POST", "/api/admin/books/" + book + "/chapters",
                "{\"title\":\"Dos\",\"slug\":\"dos\",\"content\":" + doc(t2) + "}", 201));
        write("PUT", "/api/admin/chapters/" + uno + "/publication", "{\"mode\":\"NOW\"}", 200);
        jdbc.update("update stories.chapter set announced_at = now() where id = ?::uuid", uno);
        String future = Instant.now().plus(Duration.ofDays(3)).toString();
        write("PUT", "/api/admin/chapters/" + dos + "/publication",
                "{\"mode\":\"SCHEDULE\",\"publishAt\":\"" + future + "\"}", 200);
    }

    private static final byte[] PNG = png();

    /** El documento: "Uno" corregido, "Dos" igual y un "Tres" nuevo con una imagen. */
    private List<ManuscriptBlock> manuscript(String unoText, String dosText) {
        List<ManuscriptBlock> blocks = new ArrayList<>();
        heading(blocks, "Libro I — El despertar");
        heading(blocks, "Capítulo 1 — Uno");
        paragraphs(blocks, unoText);
        heading(blocks, "Capítulo 2 — Dos");
        paragraphs(blocks, dosText);
        heading(blocks, "Capítulo 3 — Tres");
        paragraphs(blocks, t3);
        blocks.add(new ManuscriptBlock(blocks.size(), BlockType.IMAGE, List.of(), null, null, null, null, null,
                false, false, null, sha256(PNG), "Mapa", null, null, List.of()));
        return blocks;
    }

    private String upload(List<ManuscriptBlock> blocks, String target) throws Exception {
        String session = idOf(write("POST", "/api/admin/sync/sessions", "{" + target + ",\"fileName\":\"saga.docx\","
                + "\"format\":\"DOCX\",\"fileSize\":12345,\"fileSha256\":\"" + "c".repeat(64)
                + "\",\"extractorVersion\":\"docx-1\"}", 201));
        int chunk = 0;
        for (int from = 0; from < blocks.size(); from += 20) {
            List<ManuscriptBlock> part = blocks.subList(from, Math.min(blocks.size(), from + 20));
            write("PUT", "/api/admin/sync/sessions/" + session + "/chunks/" + chunk++,
                    "{\"firstSeq\":" + from + ",\"blocks\":" + JSON.writeValueAsString(part) + "}", 200);
        }
        if (blocks.stream().anyMatch(b -> b.type() == BlockType.IMAGE)) {
            binary(session, sha256(PNG), PNG, 200);
        }
        return session;
    }

    private JsonNode analyze(String session) throws Exception {
        return JSON.readTree(write("POST", "/api/admin/sync/sessions/" + session + "/analyze", null, 200).body())
                .path("data");
    }

    private static JsonNode item(JsonNode analysis, String title, String kind) {
        for (JsonNode item : analysis.path("items")) {
            if (title.equals(item.path("title").asString()) && kind.equals(item.path("kind").asString())) {
                return item;
            }
        }
        throw new AssertionError("no item " + title);
    }

    private Map<String, Object> row(String chapter) {
        return jdbc.queryForMap("select title, slug, content, version, position, publish_at, announced_at, "
                + "created_at, updated_at from stories.chapter where id = ?::uuid", chapter);
    }

    // ------------------------------------------------------------------------------------------------- pruebas

    @Test
    void appliesOnlyWhatChangedAndNeverTouchesPublicationOrAnnouncements() throws Exception {
        existingStory();
        Map<String, Object> unoBefore = row(uno);
        Map<String, Object> dosBefore = row(dos);
        List<String> pendingBefore = chapterRepository.findUnannounced(Instant.now().plus(Duration.ofDays(30)), 50)
                .stream().map(ChapterSummary::slug).toList();
        String unoEdited = t1.replaceFirst(" ", " muy ");

        String session = upload(manuscript(unoEdited, t2), "\"storyId\":\"" + story + "\"");
        JsonNode analysis = analyze(session);

        assertThat(item(analysis, "El despertar", "BOOK").path("status").asString()).isEqualTo("UNCHANGED");
        JsonNode unoItem = item(analysis, "Uno", "CHAPTER");
        assertThat(unoItem.path("status").asString()).isEqualTo("MODIFIED");
        assertThat(unoItem.path("publication").asString()).isEqualTo("PUBLISHED");
        assertThat(item(analysis, "Dos", "CHAPTER").path("status").asString()).isEqualTo("UNCHANGED");
        assertThat(item(analysis, "Tres", "CHAPTER").path("status").asString()).isEqualTo("NEW");
        assertThat(analysis.path("summary").path("conflicts").asInt()).isZero();

        // Vista previa: el texto del documento y el de la web, lado a lado.
        JsonNode compare = JSON.readTree(write("GET", "/api/admin/sync/sessions/" + session + "/items/"
                + unoItem.path("key").asString() + "/content", null, 200).body()).path("data");
        assertThat(compare.path("incoming").toString()).contains("muy");
        assertThat(compare.path("current").toString()).doesNotContain("muy");

        JsonNode report = JSON.readTree(write("POST", "/api/admin/sync/sessions/" + session + "/apply", null, 200)
                .body()).path("data");
        assertThat(report.path("chaptersUpdated").asInt()).isEqualTo(1);
        assertThat(report.path("chaptersCreated").asInt()).isEqualTo(1);
        assertThat(report.path("imagesUploaded").asInt()).isEqualTo(1);

        Map<String, Object> unoAfter = row(uno);
        assertThat(unoAfter.get("content").toString()).contains("muy");
        assertThat(unoAfter.get("version")).isEqualTo(((Integer) unoBefore.get("version")) + 1);
        for (String same : List.of("slug", "position", "publish_at", "announced_at", "created_at")) {
            assertThat(unoAfter.get(same)).as(same).isEqualTo(unoBefore.get(same));
        }
        assertThat(row(dos)).isEqualTo(dosBefore);

        Map<String, Object> tres = jdbc.queryForMap("select id, slug, content, position, publish_at, announced_at, "
                + "version from stories.chapter where book_id = ?::uuid and title = 'Tres'", book);
        assertThat(tres.get("publish_at")).isNull();
        assertThat(tres.get("announced_at")).isNull();
        assertThat(tres.get("position")).isEqualTo(2);
        assertThat(tres.get("slug")).isEqualTo("tres");
        String tresContent = tres.get("content").toString();
        assertThat(TiptapDocument.validateAndCountWords(JSON.readTree(tresContent), PREFIX)).isEqualTo(300);
        assertThat(TiptapDocument.validateAndCountWords(JSON.readTree(unoAfter.get("content").toString()), PREFIX))
                .isEqualTo(401);
        String imagePath = "chapters/sync/" + sha256(PNG) + ".png";
        assertThat(tresContent).contains(PREFIX + imagePath);
        assertThat(STORED).containsKey(imagePath);
        assertThat(jdbc.queryForObject("select sha256 from stories.image where storage_path = ?", String.class,
                imagePath)).isEqualTo(sha256(PNG));

        // Los anuncios pendientes no cambian: lo nuevo es borrador.
        assertThat(chapterRepository.findUnannounced(Instant.now().plus(Duration.ofDays(30)), 50).stream()
                .map(ChapterSummary::slug).toList()).isEqualTo(pendingBefore);

        // La sesion queda aplicada, con su informe, y sin los datos temporales.
        JsonNode view = JSON.readTree(write("GET", "/api/admin/sync/sessions/" + session, null, 200).body())
                .path("data");
        assertThat(view.path("session").path("status").asString()).isEqualTo("APPLIED");
        assertThat(view.path("report").path("chaptersCreated").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from sync.block_chunk", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from sync.image", Integer.class)).isZero();
        write("POST", "/api/admin/sync/sessions/" + session + "/apply", null, 409);

        // Volver a sincronizar el mismo documento no cambia nada y reutiliza la imagen.
        String again = upload(manuscript(unoEdited, t2), "\"storyId\":\"" + story + "\"");
        JsonNode second = analyze(again);
        assertThat(second.path("summary").path("unchanged").asInt()).isEqualTo(4);
        write("POST", "/api/admin/sync/sessions/" + again + "/apply", null, 422);
    }

    @Test
    void anyEditBetweenAnalysisAndApplyPreventsApplying() throws Exception {
        existingStory();
        List<Consumer<String>> edits = List.of(
                s -> call("PUT", "/api/admin/chapters/" + dos, "{\"title\":\"Dos\",\"slug\":\"dos\",\"content\":"
                        + doc(t2 + " fin") + ",\"version\":" + version(dos) + "}", 200),
                s -> call("POST", "/api/admin/books/" + book + "/chapters",
                        "{\"title\":\"Extra\",\"slug\":\"extra-" + s.substring(0, 8) + "\",\"content\":" + doc(t3)
                                + "}", 201),
                s -> call("PUT", "/api/admin/books/" + book + "/chapters/order",
                        "{\"ids\":" + JSON.writeValueAsString(order()) + "}", 200),
                s -> call("PUT", "/api/admin/chapters/" + dos + "/publication", "{\"mode\":\"NOW\"}", 200),
                s -> call("PUT", "/api/admin/books/" + book,
                        "{\"kind\":\"BOOK\",\"title\":\"Otro titulo\",\"slug\":\"el-despertar\"}", 200));
        for (Consumer<String> edit : edits) {
            String session = upload(manuscript(t1 + " editado", t2), "\"storyId\":\"" + story + "\"");
            analyze(session);
            long chaptersBefore = count();

            edit.accept(session);
            Map<String, Object> unoBefore = row(uno);
            Map<String, Object> dosBefore = row(dos);
            HttpResponse<String> response = write("POST", "/api/admin/sync/sessions/" + session + "/apply", null,
                    409);

            assertThat(response.body()).contains("SYN-0419");
            assertThat(row(uno)).isEqualTo(unoBefore);
            assertThat(row(dos)).isEqualTo(dosBefore);
            assertThat(count()).isEqualTo(chaptersBefore + (edit == edits.get(1) ? 1 : 0));
            assertThat(STORED).isEmpty();
            write("DELETE", "/api/admin/sync/sessions/" + session, null, 200);
        }
    }

    @Test
    void twoAppliesAtOnceApplyOnlyOnce() throws Exception {
        existingStory();
        String session = upload(manuscript(t1 + " editado", t2), "\"storyId\":\"" + story + "\"");
        analyze(session);

        List<CompletableFuture<Integer>> applies = List.of(
                CompletableFuture.supplyAsync(() -> status("POST", "/api/admin/sync/sessions/" + session + "/apply")),
                CompletableFuture.supplyAsync(() -> status("POST", "/api/admin/sync/sessions/" + session + "/apply")));

        assertThat(applies.stream().map(CompletableFuture::join).toList()).containsExactlyInAnyOrder(200, 409);
        assertThat(jdbc.queryForObject("select count(*) from stories.chapter where title = 'Tres'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void conflictsMustBeResolvedBeforeApplying() throws Exception {
        existingStory();
        // "Dos" reescrito por completo: mismo titulo y numero, otro texto. Nunca se sobrescribe sin preguntar.
        String session = upload(manuscript(t1, words(99, 500)), "\"storyId\":\"" + story + "\"");
        JsonNode analysis = analyze(session);
        JsonNode conflict = item(analysis, "Dos", "CHAPTER");
        assertThat(conflict.path("status").asString()).isEqualTo("CONFLICT");
        assertThat(conflict.path("included").asBoolean()).isFalse();

        write("POST", "/api/admin/sync/sessions/" + session + "/apply", null, 422);
        Map<String, Object> dosBefore = row(dos);

        // El administrador confirma que es el mismo capitulo: se actualiza.
        JsonNode decided = JSON.readTree(write("PATCH", "/api/admin/sync/sessions/" + session + "/decisions",
                "{\"decisions\":[{\"itemKey\":\"" + conflict.path("key").asString() + "\",\"matchTo\":\"" + dos
                        + "\"}]}", 200).body()).path("data");
        assertThat(item(decided, "Dos", "CHAPTER").path("status").asString()).isEqualTo("MODIFIED");
        write("PATCH", "/api/admin/sync/sessions/" + session + "/decisions",
                "{\"decisions\":[{\"itemKey\":\"nope\",\"include\":false}]}", 400);

        write("POST", "/api/admin/sync/sessions/" + session + "/apply", null, 200);
        Map<String, Object> dosAfter = row(dos);
        assertThat(dosAfter.get("content")).isNotEqualTo(dosBefore.get("content"));
        assertThat(dosAfter.get("publish_at")).isEqualTo(dosBefore.get("publish_at"));
    }

    @Test
    void absentChaptersAreReportedAndNeverDeleted() throws Exception {
        existingStory();
        List<ManuscriptBlock> blocks = new ArrayList<>();
        heading(blocks, "Libro I — El despertar");
        heading(blocks, "Capítulo 1 — Uno");
        paragraphs(blocks, t1);
        String session = upload(blocks, "\"storyId\":\"" + story + "\"");
        JsonNode analysis = analyze(session);

        assertThat(item(analysis, "Dos", "CHAPTER").path("status").asString()).isEqualTo("ABSENT");
        write("POST", "/api/admin/sync/sessions/" + session + "/apply", null, 422);
        assertThat(count()).isEqualTo(2);
    }

    @Test
    void createsANewStoryFromTheDocument() throws Exception {
        String session = upload(manuscript(t1, t2), "\"newStoryTitle\":\"Nueva saga\"");
        analyze(session);
        JsonNode report = JSON.readTree(write("POST", "/api/admin/sync/sessions/" + session + "/apply", null, 200)
                .body()).path("data");

        assertThat(report.path("storyCreated").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("select slug from stories.story", String.class)).isEqualTo("nueva-saga");
        assertThat(jdbc.queryForObject("select count(*) from stories.chapter where publish_at is null",
                Integer.class)).isEqualTo(3);
    }

    @Test
    void validatesEverythingTheBrowserSends() throws Exception {
        existingStory();
        String session = idOf(write("POST", "/api/admin/sync/sessions", "{\"storyId\":\"" + story + "\","
                + "\"fileName\":\"saga.docx\",\"format\":\"DOCX\",\"fileSize\":1,\"fileSha256\":\"" + "c".repeat(64)
                + "\",\"extractorVersion\":\"docx-1\"}", 201));
        String base = "/api/admin/sync/sessions/" + session;

        // Sin sesion de administrador, o desde otro origen.
        assertThat(send(HttpRequest.newBuilder(uri(base)).GET()).statusCode()).isEqualTo(401);
        assertThat(send(HttpRequest.newBuilder(uri(base + "/apply")).POST(HttpRequest.BodyPublishers.noBody())
                .header("Cookie", cookie).header("Origin", "http://evil.test")).statusCode()).isEqualTo(403);

        // Bloques fuera de orden, imagen sin huella valida o que no coincide, imagen que no es imagen.
        write("PUT", base + "/chunks/0", "{\"firstSeq\":5,\"blocks\":" + JSON.writeValueAsString(
                List.of(ManuscriptBlock.paragraph(5, "x"))) + "}", 409);
        write("PUT", base + "/chunks/0", "{\"firstSeq\":0,\"blocks\":" + JSON.writeValueAsString(
                List.of(ManuscriptBlock.paragraph(1, "x"))) + "}", 400);
        binary(session, "d".repeat(64), PNG, 400);
        binary(session, sha256("<svg/>".getBytes()), "<svg/>".getBytes(), 400);
        binary(session, "not-a-hash", PNG, 400);

        // Partes demasiado grandes: se rechazan antes de leerlas.
        String huge = "{\"firstSeq\":0,\"blocks\":[{\"seq\":0,\"type\":\"PARAGRAPH\",\"runs\":[{\"text\":\""
                + "a".repeat(5 * 1024 * 1024) + "\"}]}]}";
        write("PUT", base + "/chunks/0", huge, 413);

        // Analizar sin documento, o con correcciones que no existen.
        write("POST", base + "/analyze", null, 409);
        write("PUT", base + "/chunks/0", "{\"firstSeq\":0,\"blocks\":" + JSON.writeValueAsString(
                List.of(ManuscriptBlock.paragraph(0, "x"))) + "}", 200);
        write("POST", base + "/analyze", "{\"overrides\":[{\"seq\":99,\"role\":\"CHAPTER\"}]}", 400);

        // Como mucho tres sincronizaciones abiertas.
        upload(List.of(ManuscriptBlock.paragraph(0, "x")), "\"storyId\":\"" + story + "\"");
        upload(List.of(ManuscriptBlock.paragraph(0, "x")), "\"storyId\":\"" + story + "\"");
        write("POST", "/api/admin/sync/sessions", "{\"storyId\":\"" + story + "\",\"fileName\":\"saga.docx\","
                + "\"format\":\"DOCX\",\"fileSize\":1,\"fileSha256\":\"" + "c".repeat(64)
                + "\",\"extractorVersion\":\"docx-1\"}", 429);
        write("DELETE", base, null, 200);
        write("DELETE", base, null, 409);
    }

    @Test
    void reordersOnlyWhenTheAdminAcceptsTheDocumentOrder() throws Exception {
        existingStory();
        Map<String, Object> unoBefore = row(uno);
        Map<String, Object> dosBefore = row(dos);
        // El documento trae "Dos" antes que "Uno" y un capitulo nuevo entre ambos.
        List<ManuscriptBlock> blocks = chapters("Dos", "Medio", "Uno");

        // Sin aceptar el orden: nada existente se mueve y lo nuevo va al final.
        String first = upload(blocks, "\"storyId\":\"" + story + "\"");
        JsonNode analysis = analyze(first);
        assertThat(analysis.path("orderDiffers").asBoolean()).isTrue();
        JsonNode change = analysis.path("reorder").get(0);
        assertThat(change.path("kind").asString()).isEqualTo("CHAPTER");
        assertThat(titles(change.path("current"))).containsExactly("Uno", "Dos");
        assertThat(titles(change.path("proposed"))).containsExactly("Dos", "Medio", "Uno");
        JsonNode firstReport = apply(first);
        assertThat(firstReport.path("chaptersMoved").asInt()).isZero();
        assertThat(positions()).containsExactly("Uno", "Dos", "Medio");

        // Con el orden aceptado: se reordena, en dos fases, sin tocar texto, publicacion ni anuncios.
        String second = upload(blocks, "\"storyId\":\"" + story + "\"");
        JsonNode reanalysis = analyze(second);
        assertThat(titles(reanalysis.path("reorder").get(0).path("proposed"))).containsExactly("Dos", "Medio", "Uno");
        decideOrder(second, true);
        assertThat(view(second).path("session").path("applyDocumentOrder").asBoolean()).isTrue();
        JsonNode report = apply(second);

        assertThat(positions()).containsExactly("Dos", "Medio", "Uno");
        assertThat(report.path("chaptersMoved").asInt()).isEqualTo(3);
        assertThat(report.path("chaptersUpdated").asInt()).isZero();
        assertThat(lineOf(report, "Uno").path("moved").asBoolean()).isTrue();
        assertThat(lineOf(report, "Uno").path("action").asString()).isEqualTo("UNCHANGED");
        Map<String, Object> unoAfter = row(uno);
        Map<String, Object> dosAfter = row(dos);
        for (String same : List.of("title", "slug", "content", "version", "publish_at", "announced_at",
                "created_at", "updated_at")) {
            assertThat(unoAfter.get(same)).as(same).isEqualTo(unoBefore.get(same));
            assertThat(dosAfter.get(same)).as(same).isEqualTo(dosBefore.get(same));
        }
        assertThat(jdbc.queryForObject("select min(position) from stories.chapter", Integer.class)).isZero();

        // Historial del relato: las dos sincronizaciones, la mas reciente primero, sin el detalle por elemento.
        JsonNode history = JSON.readTree(write("GET", "/api/admin/sync/history?storyId=" + story, null, 200)
                .body()).path("data");
        assertThat(history).hasSize(2);
        assertThat(history.get(0).path("session").path("id").asString()).isEqualTo(second);
        assertThat(history.get(0).path("report").path("chaptersMoved").asInt()).isEqualTo(3);
        assertThat(history.get(0).path("report").path("lines")).isEmpty();
        assertThat(history.get(1).path("report").path("chaptersCreated").asInt()).isEqualTo(1);
        // El informe completo sigue disponible, con el capitulo creado y el parrafo de su encabezado (marcadores).
        JsonNode line = lineOf(view(first).path("report"), "Medio");
        assertThat(line.path("action").asString()).isEqualTo("CREATED");
        assertThat(line.path("targetId").asString()).isEqualTo(jdbc.queryForObject(
                "select id::text from stories.chapter where title = 'Medio'", String.class));
        assertThat(blocks.get(line.path("headingSeq").asInt()).runs().getFirst().text()).contains("Medio");
    }

    @Test
    void anAcceptedOrderInsertsNewChaptersInTheirPlace() throws Exception {
        existingStory();
        String session = upload(chapters("Uno", "Medio", "Dos"), "\"storyId\":\"" + story + "\"");
        JsonNode analysis = analyze(session);
        assertThat(item(analysis, "Medio", "CHAPTER").path("status").asString()).isEqualTo("NEW");
        decideOrder(session, true);

        JsonNode report = apply(session);

        assertThat(positions()).containsExactly("Uno", "Medio", "Dos");
        assertThat(report.path("chaptersMoved").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select publish_at from stories.chapter where title = 'Medio'",
                Instant.class)).isNull();
    }

    @Test
    void theAcceptanceIsLostWhenTheProposedOrderChanges() throws Exception {
        existingStory();
        String session = upload(chapters("Dos", "Uno"), "\"storyId\":\"" + story + "\"");
        JsonNode analysis = analyze(session);
        decideOrder(session, true);

        // Excluir "Dos": ya no hay nada que mover, y la aceptacion anterior no vale para otro orden.
        JsonNode decided = JSON.readTree(write("PATCH", "/api/admin/sync/sessions/" + session + "/decisions",
                "{\"decisions\":[{\"itemKey\":\"" + item(analysis, "Dos", "CHAPTER").path("key").asString()
                        + "\",\"include\":false}]}", 200).body()).path("data");
        assertThat(decided.path("reorder")).isEmpty();
        assertThat(view(session).path("session").path("applyDocumentOrder").asBoolean()).isFalse();

        // Volver a analizar tambien la descarta.
        write("PATCH", "/api/admin/sync/sessions/" + session + "/decisions",
                "{\"decisions\":[{\"itemKey\":\"" + item(analysis, "Dos", "CHAPTER").path("key").asString()
                        + "\",\"include\":true}],\"applyDocumentOrder\":true}", 200);
        assertThat(view(session).path("session").path("applyDocumentOrder").asBoolean()).isTrue();
        analyze(session);
        assertThat(view(session).path("session").path("applyDocumentOrder").asBoolean()).isFalse();
        write("POST", "/api/admin/sync/sessions/" + session + "/apply", null, 422);
        assertThat(positions()).containsExactly("Uno", "Dos");
    }

    @Test
    void aReorderFromThePanelAfterAcceptingPreventsApplying() throws Exception {
        existingStory();
        String session = upload(chapters("Dos", "Uno"), "\"storyId\":\"" + story + "\"");
        analyze(session);
        decideOrder(session, true);
        write("PUT", "/api/admin/books/" + book + "/chapters/order",
                "{\"ids\":" + JSON.writeValueAsString(order()) + "}", 200);
        List<String> before = positions();

        write("POST", "/api/admin/sync/sessions/" + session + "/apply", null, 409);

        assertThat(positions()).isEqualTo(before);
    }

    @Test
    void booksAreReorderedWithoutMovingThePrologue() throws Exception {
        existingStory();
        String prologue = idOf(write("POST", "/api/admin/stories/" + story + "/books",
                "{\"kind\":\"PROLOGUE\",\"title\":\"Prólogo\",\"slug\":\"prologo\"}", 201));
        String second = idOf(write("POST", "/api/admin/stories/" + story + "/books",
                "{\"kind\":\"BOOK\",\"title\":\"La caida\",\"slug\":\"la-caida\"}", 201));
        write("POST", "/api/admin/books/" + second + "/chapters",
                "{\"title\":\"Tres\",\"slug\":\"tres\",\"content\":" + doc(t3) + "}", 201);
        List<ManuscriptBlock> blocks = new ArrayList<>();
        heading(blocks, "Libro I — La caida");
        heading(blocks, "Capítulo 1 — Tres");
        paragraphs(blocks, t3);
        heading(blocks, "Libro II — El despertar");
        heading(blocks, "Capítulo 1 — Uno");
        paragraphs(blocks, t1);
        heading(blocks, "Capítulo 2 — Dos");
        paragraphs(blocks, t2);
        String session = upload(blocks, "\"storyId\":\"" + story + "\"");
        JsonNode analysis = analyze(session);
        JsonNode change = analysis.path("reorder").get(0);
        assertThat(change.path("kind").asString()).isEqualTo("BOOK");
        assertThat(titles(change.path("proposed"))).containsExactly("La caida", "El despertar");
        decideOrder(session, true);

        JsonNode report = apply(session);

        assertThat(report.path("booksMoved").asInt()).isPositive();
        assertThat(jdbc.queryForList("select id::text from stories.book order by position", String.class))
                .containsExactly(prologue, second, book);
    }

    @Test
    void reportsSavedBeforeReorderingAreStillReadable() throws Exception {
        existingStory();
        String id = java.util.UUID.randomUUID().toString();
        String old = "{\"storyId\":\"" + story + "\",\"storyCreated\":false,\"booksCreated\":0,\"booksRenamed\":0,"
                + "\"chaptersCreated\":1,\"chaptersUpdated\":0,\"unchanged\":2,\"excluded\":0,\"absent\":0,"
                + "\"imagesUploaded\":0,\"lines\":[{\"itemKey\":\"c1\",\"kind\":\"CHAPTER\",\"action\":\"CREATED\","
                + "\"title\":\"Tres\",\"targetId\":null,\"detail\":null}],\"appliedAt\":\"2026-01-01T00:00:00Z\"}";
        jdbc.update("insert into sync.session (id, story_id, source_name, source_kind, source_size, source_sha256, "
                + "extractor_version, status, report, created_at, updated_at, expires_at) values (?::uuid, "
                + "?::uuid, 'saga.docx', 'DOCX', 1, ?, 'docx-1', 'APPLIED', ?, now(), now(), now())", id, story,
                "c".repeat(64), old);

        JsonNode history = JSON.readTree(write("GET", "/api/admin/sync/history", null, 200).body()).path("data");
        assertThat(history).hasSize(1);
        assertThat(history.get(0).path("report").path("chaptersMoved").asInt()).isZero();
        JsonNode line = view(id).path("report").path("lines").get(0);
        assertThat(line.path("moved").asBoolean()).isFalse();
        assertThat(line.path("headingSeq").isNull()).isTrue();
    }

    // ------------------------------------------------------------------------------------------------- ayudas

    /** Un libro "El despertar" con los capitulos en este orden ("Uno" y "Dos" con su texto de la web). */
    private List<ManuscriptBlock> chapters(String... titles) {
        List<ManuscriptBlock> blocks = new ArrayList<>();
        heading(blocks, "Libro I — El despertar");
        for (int i = 0; i < titles.length; i++) {
            heading(blocks, "Capítulo " + (i + 1) + " — " + titles[i]);
            String text = switch (titles[i]) {
                case "Uno" -> t1;
                case "Dos" -> t2;
                default -> words(50L + titles[i].hashCode(), 300);
            };
            paragraphs(blocks, text);
        }
        return blocks;
    }

    private JsonNode apply(String session) throws Exception {
        return JSON.readTree(write("POST", "/api/admin/sync/sessions/" + session + "/apply", null, 200).body())
                .path("data");
    }

    private JsonNode view(String session) throws Exception {
        return JSON.readTree(write("GET", "/api/admin/sync/sessions/" + session, null, 200).body()).path("data");
    }

    private void decideOrder(String session, boolean accept) throws Exception {
        write("PATCH", "/api/admin/sync/sessions/" + session + "/decisions",
                "{\"applyDocumentOrder\":" + accept + "}", 200);
    }

    private List<String> positions() {
        return jdbc.queryForList("select title from stories.chapter where book_id = ?::uuid order by position",
                String.class, book);
    }

    private static List<String> titles(JsonNode entries) {
        List<String> result = new ArrayList<>();
        entries.forEach(e -> result.add(e.path("title").asString()));
        return result;
    }

    private static JsonNode lineOf(JsonNode report, String title) {
        for (JsonNode line : report.path("lines")) {
            if (title.equals(line.path("title").asString())) {
                return line;
            }
        }
        throw new AssertionError("no line " + title);
    }


    private static String words(long seed, int count) {
        String[] syllables = {"ma", "re", "ti", "lo", "su", "ca", "ne", "dri", "ul", "an", "per", "so", "vel"};
        Random random = new Random(seed);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            int n = 2 + random.nextInt(3);
            for (int s = 0; s < n; s++) {
                sb.append(syllables[random.nextInt(syllables.length)]);
            }
        }
        return sb.toString();
    }

    private static String doc(String text) {
        StringBuilder json = new StringBuilder("{\"type\":\"doc\",\"content\":[");
        String[] paragraphs = splitParagraphs(text);
        for (int i = 0; i < paragraphs.length; i++) {
            json.append(i == 0 ? "" : ",").append("{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":\"")
                    .append(paragraphs[i]).append("\"}]}");
        }
        return json.append("]}").toString();
    }

    /** Parrafos de 50 palabras (igual en la web y en el documento). */
    private static String[] splitParagraphs(String text) {
        String[] words = text.split(" ");
        List<String> result = new ArrayList<>();
        for (int i = 0; i < words.length; i += 50) {
            result.add(String.join(" ", java.util.Arrays.copyOfRange(words, i, Math.min(words.length, i + 50))));
        }
        return result.toArray(String[]::new);
    }

    private static void heading(List<ManuscriptBlock> blocks, String text) {
        blocks.add(new ManuscriptBlock(blocks.size(), BlockType.PARAGRAPH, List.of(ManuscriptRun.plain(text)), null,
                "Heading 1", 0, "center", 1.6, true, false, null, null, null, null, null, List.of()));
    }

    private static void paragraphs(List<ManuscriptBlock> blocks, String text) {
        for (String p : splitParagraphs(text)) {
            blocks.add(ManuscriptBlock.paragraph(blocks.size(), p));
        }
    }

    private static byte[] png() {
        byte[] content = new byte[64];
        byte[] header = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(header, 0, content, 0, header.length);
        content[20] = 7;
        return content;
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private int version(String chapter) {
        return jdbc.queryForObject("select version from stories.chapter where id = ?::uuid", Integer.class, chapter);
    }

    private List<String> order() {
        List<String> ids = new ArrayList<>(jdbc.queryForList(
                "select id::text from stories.chapter where book_id = ?::uuid order by position", String.class, book));
        java.util.Collections.reverse(ids);
        return ids;
    }

    private long count() {
        return jdbc.queryForObject("select count(*) from stories.chapter", Long.class);
    }

    private void call(String method, String path, String json, int status) {
        try {
            write(method, path, json, status);
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private int status(String method, String path) {
        try {
            return send(HttpRequest.newBuilder(uri(path)).method(method, HttpRequest.BodyPublishers.noBody())
                    .header("Cookie", cookie).header("Origin", ORIGIN)).statusCode();
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private void binary(String session, String sha, byte[] data, int expected) throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder(uri("/api/admin/sync/sessions/" + session
                        + "/images/" + sha)).PUT(HttpRequest.BodyPublishers.ofByteArray(data))
                .header("Cookie", cookie).header("Origin", ORIGIN).header("Content-Type", "application/octet-stream"));
        assertThat(response.statusCode()).as("image -> " + response.body()).isEqualTo(expected);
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
        assertThat(response.statusCode()).as(method + " " + path + " -> " + abbreviate(response.body()))
                .isEqualTo(expectedStatus);
        return response;
    }

    private static String abbreviate(String body) {
        return body.length() > 600 ? body.substring(0, 600) + "..." : body;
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

package co.com.canalavuuna.integration;

import co.com.canalavuuna.MainApplication;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordMessage;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.gateways.DiscordClient;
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

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Conectar los canales de Discord y editar los mensajes desde el panel, de punta a punta (Discord simulado). Necesita Docker. */
@EnabledIf(value = "dockerAvailable", disabledReason = "Docker is not available")
@SpringBootTest(classes = {MainApplication.class, DiscordIntegrationTest.FakeDiscord.class},
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "auth.jwt.secret=integration-test-secret-0123456789abcdef",
                "app.admin.allowed-github-ids=1001",
                "app.frontend-url=http://front.test",
                "app.cors.allowed-origins=http://front.test",
                "app.discord.announcements-enabled=false",
                "spring.security.oauth2.client.registration.github.client-id=test-client-id",
                "spring.security.oauth2.client.registration.github.client-secret=test-client-secret"
        })
class DiscordIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    private static final String ORIGIN = "http://front.test";
    private static final String TOKEN = "webhook-token-secret";
    private static final Pattern STATE = Pattern.compile("[?&]state=([^&]+)");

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

    /** Discord simulado: el "code" se canjea por un webhook distinto por tipo de canal. */
    @TestConfiguration
    static class FakeDiscord {
        static final List<String> calls = new ArrayList<>();

        @Bean
        @Primary
        DiscordClient fakeDiscordClient() {
            return new DiscordClient() {
                @Override
                public boolean isConfigured() {
                    return true;
                }

                @Override
                public String authorizationUrl(String state) {
                    return "https://discord.test/oauth2/authorize?scope=webhook.incoming&state=" + state;
                }

                @Override
                public DiscordChannel connect(String code, DiscordPurpose purpose, Instant now) {
                    calls.add("connect " + code + " " + purpose);
                    String id = String.valueOf(111 + purpose.ordinal());
                    return DiscordChannel.connected(purpose, id, TOKEN, "222", "333", "Avuuna", now);
                }

                @Override
                public void send(DiscordChannel channel, DiscordMessage message, boolean notify) {
                    calls.add("send " + channel.purpose() + " notify=" + notify + " " + message.content());
                }

                @Override
                public void deleteWebhook(DiscordChannel channel) {
                    calls.add("delete " + channel.webhookId());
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
    private String session;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from discord.webhook");
        jdbc.update("delete from discord.message_template");
        FakeDiscord.calls.clear();
        session = "ca_session=" + authenticateAdmin.execute(new GithubProfile(1001, "avuuna", null, null))
                .accessToken().token();
    }

    @Test
    void adminConnectsAChannelChosenInDiscordAndManagesIt() throws Exception {
        assertThat(get("/api/admin/discord", null).statusCode()).isEqualTo(401);
        assertThat(get("/api/admin/discord/connect", null).statusCode()).isEqualTo(401);
        assertThat(get("/api/admin/discord", session).body()).contains("\"configured\":true")
                .contains("\"channels\":[]");

        // 1. El panel navega a /connect?purpose=: redirige a Discord con un state y lo guarda en una cookie.
        HttpResponse<String> connect = get("/api/admin/discord/connect?purpose=youtube", session);
        assertThat(connect.statusCode()).isEqualTo(302);
        String location = connect.headers().firstValue("Location").orElseThrow();
        assertThat(location).startsWith("https://discord.test/oauth2/authorize");
        Matcher matcher = STATE.matcher(location);
        assertThat(matcher.find()).isTrue();
        String state = matcher.group(1);
        assertThat(state).endsWith(".YOUTUBE");
        String setCookie = connect.headers().firstValue("Set-Cookie").orElseThrow();
        assertThat(setCookie).startsWith("ca_discord_state=" + state).contains("HttpOnly")
                .contains("Path=/api/admin/discord/callback").contains("SameSite=Lax");
        String stateCookie = "ca_discord_state=" + state;
        assertThat(get("/api/admin/discord/connect?purpose=otro", session).statusCode()).isEqualTo(400);

        // 2. Un callback sin la cookie (otro navegador) o con otro state no conecta nada.
        assertThat(location(get("/api/admin/discord/callback?code=c&state=" + state, session)))
                .isEqualTo("http://front.test/admin/discord?error=state");
        assertThat(location(get("/api/admin/discord/callback?code=c&state=otro.YOUTUBE",
                session + "; " + stateCookie))).isEqualTo("http://front.test/admin/discord?error=state");
        // El administrador cancelo en Discord.
        assertThat(location(get("/api/admin/discord/callback?error=access_denied&state=" + state,
                session + "; " + stateCookie))).isEqualTo("http://front.test/admin/discord?error=cancelled");
        assertThat(FakeDiscord.calls).isEmpty();

        // 3. Vuelve de Discord con el code: queda conectado el canal de YouTube y la cookie del state se borra.
        HttpResponse<String> callback = get("/api/admin/discord/callback?code=the-code&state=" + state,
                session + "; " + stateCookie);
        assertThat(location(callback)).isEqualTo("http://front.test/admin/discord?connected=YOUTUBE");
        assertThat(callback.headers().firstValue("Set-Cookie").orElseThrow()).contains("Max-Age=0");
        assertThat(FakeDiscord.calls).containsExactly("connect the-code YOUTUBE");

        String status = get("/api/admin/discord", session).body();
        assertThat(status).contains("\"purpose\":\"YOUTUBE\"").contains("\"channelId\":\"333\"")
                .contains("\"channelUrl\":\"https://discord.com/channels/222/333\"").doesNotContain(TOKEN);

        // 4. Mensaje de prueba por tipo y desconectar (escrituras: Origin del front).
        assertThat(write("POST", "/api/admin/discord/test/short", null).statusCode()).isEqualTo(200);
        assertThat(write("POST", "/api/admin/discord/test/chapter", null).statusCode()).isEqualTo(409);
        assertThat(write("POST", "/api/admin/discord/test/nada", null).statusCode()).isEqualTo(400);
        assertThat(write("DELETE", "/api/admin/discord/youtube", null).body()).contains("\"channels\":[]");
        assertThat(FakeDiscord.calls).containsExactly("connect the-code YOUTUBE",
                "send YOUTUBE notify=false 📱 Nuevo Short: **Short de ejemplo**\nhttps://www.youtube.com/@avuuna/shorts",
                "delete 112");
        assertThat(jdbc.queryForObject("select count(*) from discord.webhook", Integer.class)).isZero();
    }

    @Test
    void adminEditsMessagesAndChoosesWhoIsMentioned() throws Exception {
        String list = get("/api/admin/discord/messages", session).body();
        assertThat(list).contains("\"kind\":\"CHAPTER\"").contains("\"kind\":\"PREMIERE\"")
                .contains("\"kind\":\"LIVE\"").contains("\"usesDefaultText\":true")
                .contains("\"variables\":[\"canal\",\"titulo\",\"juego\",\"enlace\"]");

        HttpResponse<String> invalid = write("PUT", "/api/admin/discord/messages/video",
                "{\"text\":\"Nuevo video\",\"mention\":\"NONE\"}");
        assertThat(invalid.statusCode()).isEqualTo(400);
        assertThat(invalid.body()).contains("DSC-0401").contains("{enlace}");
        assertThat(write("PUT", "/api/admin/discord/messages/video",
                "{\"text\":\"{enlace}\",\"mention\":\"ROLE\",\"roleId\":\"x\"}").statusCode()).isEqualTo(400);

        HttpResponse<String> saved = write("PUT", "/api/admin/discord/messages/premiere",
                "{\"text\":\"¡Estreno! {titulo}\\n{enlace}\",\"mention\":\"EVERYONE\"}");
        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(saved.body()).contains("\"mention\":\"EVERYONE\"").contains("\"usesDefaultText\":false");
        assertThat(jdbc.queryForObject("select text from discord.message_template where kind = 'PREMIERE'",
                String.class)).isEqualTo("¡Estreno! {titulo}\n{enlace}");

        HttpResponse<String> reset = write("DELETE", "/api/admin/discord/messages/premiere/text", null);
        assertThat(reset.body()).contains("\"usesDefaultText\":true").contains("\"mention\":\"EVERYONE\"");
        // El texto por defecto no se copia: si cambia en una version nueva, llega solo.
        assertThat(jdbc.queryForObject("select text from discord.message_template where kind = 'PREMIERE'",
                String.class)).isNull();
    }

    private static String location(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(302);
        return response.headers().firstValue("Location").orElseThrow();
    }

    private HttpResponse<String> get(String path, String cookie) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).GET();
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> write(String method, String path, String json)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json))
                .header("Cookie", session)
                .header("Origin", ORIGIN)
                .header("Content-Type", "application/json")
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}

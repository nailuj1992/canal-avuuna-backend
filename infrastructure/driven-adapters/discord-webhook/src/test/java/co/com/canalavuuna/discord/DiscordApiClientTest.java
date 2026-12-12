package co.com.canalavuuna.discord;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.story.ChapterRelease;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Contra un servidor HTTP local que imita la API de Discord (token OAuth2 y webhooks). */
class DiscordApiClientTest {

    private static final String SECRET = "app-s3cr3t";
    private static final String TOKEN = "webhook-s3cr3t";
    private static final Instant NOW = Instant.parse("2026-12-12T15:00:00Z");
    private static final ChapterRelease RELEASE = new ChapterRelease(UUID.randomUUID(), "El Legado de la Luz", "saga",
            "Libro uno", "libro-1", "El *despertar* @everyone", "el-despertar", NOW);
    private static final DiscordChannel CHANNEL = DiscordChannel.connected("111", TOKEN, "222", "333", "Avuuna", NOW);

    private HttpServer server;
    private final List<String> requests = new ArrayList<>();
    private final List<String> bodies = new ArrayList<>();
    private final List<String> authorizations = new ArrayList<>();
    private int status = 200;
    private String response = "{\"id\":\"1\"}";
    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
                    + exchange.getRequestHeaders().getFirst("Content-Type"));
            authorizations.add(String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private DiscordApiClient client() {
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        return new DiscordApiClient(new DiscordProperties("123456", SECRET, Duration.ofSeconds(5)),
                "https://avuuna.test/", "https://avuuna.test", base, base + "/api/v10");
    }

    @Test
    void authorizationAsksForAWebhookAndComesBackThroughTheFront() {
        assertThat(client().authorizationUrl("a b"))
                .endsWith("/oauth2/authorize?response_type=code&scope=webhook.incoming&client_id=123456"
                        + "&redirect_uri=https%3A%2F%2Favuuna.test%2Fapi%2Fadmin%2Fdiscord%2Fcallback&state=a+b");
    }

    @Test
    void exchangesTheCodeForTheWebhookOfTheChosenChannel() {
        response = "{\"access_token\":\"x\",\"webhook\":{\"id\":\"111\",\"token\":\"" + TOKEN + "\","
                + "\"guild_id\":\"222\",\"channel_id\":\"333\",\"name\":\"Avuuna\"}}";

        DiscordChannel channel = client().connect("the-code", NOW);

        assertThat(requests).containsExactly("POST /api/v10/oauth2/token application/x-www-form-urlencoded");
        assertThat(bodies.getFirst()).isEqualTo("grant_type=authorization_code&code=the-code"
                + "&redirect_uri=https%3A%2F%2Favuuna.test%2Fapi%2Fadmin%2Fdiscord%2Fcallback");
        assertThat(authorizations.getFirst()).isEqualTo("Basic " + Base64.getEncoder()
                .encodeToString(("123456:" + SECRET).getBytes(StandardCharsets.UTF_8)));
        assertThat(channel).isEqualTo(CHANNEL);
    }

    @Test
    void rejectedCodeOrMissingWebhookFailsWithoutSecrets() {
        status = 400;
        response = "{\"error\":\"invalid_grant\"}";
        assertThatThrownBy(() -> client().connect("bad", NOW))
                .isInstanceOf(DiscordRequestFailedException.class)
                .satisfies(e -> assertThat(((DiscordRequestFailedException) e).getDetail())
                        .contains("HTTP 400").contains("invalid_grant").doesNotContain(SECRET));

        status = 200;
        response = "{\"access_token\":\"x\"}";
        assertThatThrownBy(() -> client().connect("code", NOW)).isInstanceOf(DiscordRequestFailedException.class);
    }

    @Test
    void announcesWithTheShareLinkAndBlocksMentionsFromTitles() {
        client().announce(CHANNEL, RELEASE);

        assertThat(requests).containsExactly("POST /api/v10/webhooks/111/" + TOKEN + "?wait=true application/json");
        JsonNode body = json.readTree(bodies.getFirst());
        assertThat(body.path("content").asString())
                .startsWith("📖 Nuevo capítulo de **El Legado de la Luz** · Libro uno\n")
                .contains("## El \\*despertar\\* @everyone\n")
                .endsWith("https://avuuna.test/share/saga/libro-1/el-despertar");
        assertThat(body.path("allowed_mentions").path("parse").size()).isZero();
        assertThat(body.path("allowed_mentions").has("roles")).isFalse();
    }

    @Test
    void mentionsOnlyTheConfiguredRole() {
        client().announce(CHANNEL.withRole("987654321"), RELEASE);

        JsonNode body = json.readTree(bodies.getFirst());
        assertThat(body.path("content").asString()).startsWith("<@&987654321> ");
        assertThat(body.path("allowed_mentions").path("roles").get(0).asString()).isEqualTo("987654321");
    }

    @Test
    void testMessageMentionsNobody() {
        client().sendTest(CHANNEL.withRole("987654321"));

        JsonNode body = json.readTree(bodies.getFirst());
        assertThat(body.path("content").asString()).contains("Avuuna & Náiluj").doesNotContain("<@&");
        assertThat(body.path("allowed_mentions").has("roles")).isFalse();
    }

    @Test
    void deletedWebhookIsExplainedAndNeverLeaksItsToken() {
        status = 404;
        response = "{\"message\":\"Unknown Webhook\",\"code\":10015}";

        assertThatThrownBy(() -> client().announce(CHANNEL, RELEASE))
                .isInstanceOf(DiscordRequestFailedException.class)
                .hasMessageNotContaining(TOKEN)
                .satisfies(e -> assertThat(((DiscordRequestFailedException) e).getDetail())
                        .contains("connect the channel again").doesNotContain(TOKEN));
    }

    @Test
    void unreachableDiscordFailsWithoutLeakingTheToken() {
        DiscordApiClient client = client();
        server.stop(0);

        assertThatThrownBy(() -> client.announce(CHANNEL, RELEASE))
                .isInstanceOf(DiscordRequestFailedException.class)
                .hasMessageNotContaining(TOKEN)
                .hasNoCause();
    }

    @Test
    void deletingAWebhookThatIsAlreadyGoneIsFine() {
        status = 404;
        response = "";
        client().deleteWebhook(CHANNEL);
        assertThat(requests).containsExactly("DELETE /api/v10/webhooks/111/" + TOKEN + " null");

        status = 500;
        assertThatThrownBy(() -> client().deleteWebhook(CHANNEL)).isInstanceOf(DiscordRequestFailedException.class);
    }

    @Test
    void propertiesHideTheSecret() {
        DiscordProperties properties = new DiscordProperties(" 123 ", SECRET, null);
        assertThat(properties.configured()).isTrue();
        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(properties.toString()).doesNotContain(SECRET);
        assertThat(new DiscordProperties("123", "", null).configured()).isFalse();
        assertThatThrownBy(() -> new DiscordProperties("abc", SECRET, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void escapesDiscordMarkdown() {
        assertThat(DiscordApiClient.escape("a_b*c~d`e|f>g\nh")).isEqualTo("a\\_b\\*c\\~d\\`e\\|f\\>g h");
    }
}

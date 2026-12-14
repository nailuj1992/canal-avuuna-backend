package co.com.canalavuuna.discord;

import co.com.canalavuuna.model.discord.DiscordCard;
import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordMessage;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.Mention;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Contra un servidor HTTP local que imita la API de Discord (token OAuth2 y webhooks). */
class DiscordApiClientTest {

    private static final String SECRET = "app-s3cr3t";
    private static final String TOKEN = "webhook-s3cr3t";
    private static final Instant NOW = Instant.parse("2026-12-12T15:00:00Z");
    private static final DiscordMessage MESSAGE = new DiscordMessage("📖 Nuevo capítulo\n@everyone", Mention.NONE,
            null);
    private static final DiscordChannel CHANNEL = DiscordChannel.connected(DiscordPurpose.YOUTUBE, "111", TOKEN, "222",
            "333", "Avuuna", NOW);

    private HttpServer server;
    private final List<String> requests = new ArrayList<>();
    private final List<String> bodies = new ArrayList<>();
    private final List<String> authorizations = new ArrayList<>();
    private int status = 200;
    /** Si hay, se usan en orden antes que {@code status}. */
    private final java.util.Deque<Integer> statuses = new java.util.ArrayDeque<>();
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
            exchange.sendResponseHeaders(statuses.isEmpty() ? status : statuses.poll(), bytes.length == 0 ? -1 : bytes.length);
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
                "https://avuuna.test/", base, base + "/api/v10");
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

        DiscordChannel channel = client().connect("the-code", DiscordPurpose.YOUTUBE, NOW);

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
        assertThatThrownBy(() -> client().connect("bad", DiscordPurpose.YOUTUBE, NOW))
                .isInstanceOf(DiscordRequestFailedException.class)
                .satisfies(e -> assertThat(((DiscordRequestFailedException) e).getDetail())
                        .contains("HTTP 400").contains("invalid_grant").doesNotContain(SECRET));

        status = 200;
        response = "{\"access_token\":\"x\"}";
        assertThatThrownBy(() -> client().connect("code", DiscordPurpose.YOUTUBE, NOW)).isInstanceOf(DiscordRequestFailedException.class);
    }

    @Test
    void sendsTheTextAsIsAndBlocksMentionsWrittenInIt() {
        client().send(CHANNEL, MESSAGE, true);

        assertThat(requests).containsExactly("POST /api/v10/webhooks/111/" + TOKEN + "?wait=true application/json");
        JsonNode body = json.readTree(bodies.getFirst());
        assertThat(body.path("content").asString()).isEqualTo("📖 Nuevo capítulo\n@everyone");
        assertThat(body.path("allowed_mentions").path("parse").size()).isZero();
        assertThat(body.path("allowed_mentions").has("roles")).isFalse();
    }

    @Test
    void aCardGoesAsAnEmbedWithALinkButton() {
        client().send(CHANNEL, MESSAGE.withCard(card()), true);

        assertThat(requests).containsExactly("POST /api/v10/webhooks/111/" + TOKEN
                + "?wait=true&with_components=true application/json");
        JsonNode body = json.readTree(bodies.getFirst());
        JsonNode embed = body.path("embeds").get(0);
        assertThat(embed.path("author").path("name").asString()).isEqualTo("Nailuj_ está en directo en Twitch");
        assertThat(embed.path("author").path("icon_url").asString()).isEqualTo("https://static-cdn.jtvnw.net/a.png");
        assertThat(embed.path("title").asString()).isEqualTo("Conociendo Praga");
        assertThat(embed.path("url").asString()).isEqualTo("https://www.twitch.tv/nailuj_");
        assertThat(embed.path("color").asInt()).isEqualTo(0x9146FF);
        assertThat(embed.path("fields").get(0).path("name").asString()).isEqualTo("Categoría");
        assertThat(embed.path("fields").get(0).path("inline").asBoolean()).isTrue();
        assertThat(embed.path("image").path("url").asString()).isEqualTo("https://static-cdn.jtvnw.net/p.jpg");
        assertThat(embed.path("footer").path("text").asString()).isEqualTo("Twitch");
        assertThat(embed.path("timestamp").asString()).isEqualTo(NOW.toString());
        JsonNode button = body.path("components").get(0).path("components").get(0);
        assertThat(button.path("type").asInt()).isEqualTo(2);
        assertThat(button.path("style").asInt()).isEqualTo(5);
        assertThat(button.path("label").asString()).isEqualTo("Ver directo");
        assertThat(button.path("url").asString()).isEqualTo("https://www.twitch.tv/nailuj_");
    }

    @Test
    void ifDiscordRejectsTheButtonTheCardIsSentWithoutIt() {
        statuses.add(400);

        client().send(CHANNEL, MESSAGE.withCard(card()), true);

        assertThat(requests).hasSize(2);
        assertThat(requests.get(1)).isEqualTo("POST /api/v10/webhooks/111/" + TOKEN + "?wait=true application/json");
        JsonNode retry = json.readTree(bodies.get(1));
        assertThat(retry.has("components")).isFalse();
        assertThat(retry.path("embeds").get(0).path("title").asString()).isEqualTo("Conociendo Praga");
    }

    @Test
    void cardUrlsThatAreNotHttpsAreLeftOut() {
        client().send(CHANNEL, MESSAGE.withCard(new DiscordCard("Autor", "http://x/a.png", "T", "javascript:x",
                List.of(), "http://x/p.jpg", null, null, 1, "Ver")), true);

        JsonNode body = json.readTree(bodies.getFirst());
        JsonNode embed = body.path("embeds").get(0);
        assertThat(embed.has("url")).isFalse();
        assertThat(embed.has("image")).isFalse();
        assertThat(embed.path("author").has("icon_url")).isFalse();
        assertThat(body.has("components")).isFalse();
    }

    private static DiscordCard card() {
        return new DiscordCard("Nailuj_ está en directo en Twitch", "https://static-cdn.jtvnw.net/a.png",
                "Conociendo Praga", "https://www.twitch.tv/nailuj_",
                List.of(new DiscordCard.Field("Categoría", "IRL", true),
                        new DiscordCard.Field("Espectadores", "0", true)),
                "https://static-cdn.jtvnw.net/p.jpg", "Twitch", NOW, 0x9146FF, "Ver directo");
    }

    @Test
    void notifiesOnlyTheChosenMention() {
        client().send(CHANNEL, new DiscordMessage("<@&987654321> x", Mention.ROLE, "987654321"), true);
        client().send(CHANNEL, new DiscordMessage("@everyone x", Mention.EVERYONE, null), true);
        client().send(CHANNEL, new DiscordMessage("@here x", Mention.HERE, null), true);

        JsonNode role = json.readTree(bodies.get(0)).path("allowed_mentions");
        assertThat(role.path("parse").size()).isZero();
        assertThat(role.path("roles").get(0).asString()).isEqualTo("987654321");
        assertThat(json.readTree(bodies.get(1)).path("allowed_mentions").path("parse").get(0).asString())
                .isEqualTo("everyone");
        assertThat(json.readTree(bodies.get(2)).path("allowed_mentions").path("parse").get(0).asString())
                .isEqualTo("everyone");
    }

    @Test
    void testMessagesShowTheMentionButNotifyNobody() {
        client().send(CHANNEL, new DiscordMessage("<@&987654321> x", Mention.ROLE, "987654321"), false);
        client().send(CHANNEL, new DiscordMessage("@everyone x", Mention.EVERYONE, null), false);

        for (String sent : bodies) {
            JsonNode mentions = json.readTree(sent).path("allowed_mentions");
            assertThat(mentions.path("parse").size()).isZero();
            assertThat(mentions.has("roles")).isFalse();
        }
    }

    @Test
    void deletedWebhookIsExplainedAndNeverLeaksItsToken() {
        status = 404;
        response = "{\"message\":\"Unknown Webhook\",\"code\":10015}";

        assertThatThrownBy(() -> client().send(CHANNEL, MESSAGE, true))
                .isInstanceOf(DiscordRequestFailedException.class)
                .hasMessageNotContaining(TOKEN)
                .satisfies(e -> assertThat(((DiscordRequestFailedException) e).getDetail())
                        .contains("connect the channel again").doesNotContain(TOKEN));
    }

    @Test
    void unreachableDiscordFailsWithoutLeakingTheToken() {
        DiscordApiClient client = client();
        server.stop(0);

        assertThatThrownBy(() -> client.send(CHANNEL, MESSAGE, true))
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
}

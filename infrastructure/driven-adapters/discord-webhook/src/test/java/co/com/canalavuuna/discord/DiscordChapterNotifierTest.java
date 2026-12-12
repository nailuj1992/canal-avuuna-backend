package co.com.canalavuuna.discord;

import co.com.canalavuuna.model.story.ChapterRelease;
import co.com.canalavuuna.model.story.exceptions.AnnouncementFailedException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Contra un servidor HTTP local que imita el webhook de Discord. */
class DiscordChapterNotifierTest {

    private static final String TOKEN = "s3cr3t-token";
    private static final ChapterRelease RELEASE = new ChapterRelease(UUID.randomUUID(), "El Legado de la Luz", "saga",
            "Libro uno", "libro-1", "El *despertar* @everyone", "el-despertar", Instant.parse("2026-12-12T15:00:00Z"));

    private HttpServer server;
    private final List<String> requests = new ArrayList<>();
    private final List<String> bodies = new ArrayList<>();
    private int status = 200;
    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
                    + exchange.getRequestHeaders().getFirst("Content-Type"));
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = (status == 200 ? "{\"id\":\"1\"}" : "{\"message\":\"Unknown Webhook\",\"code\":10015}")
                    .getBytes(StandardCharsets.UTF_8);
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

    private DiscordChapterNotifier notifier(String roleId) {
        URI webhook = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/webhooks/123/" + TOKEN);
        return new DiscordChapterNotifier(webhook, roleId, "https://avuuna.test/", Duration.ofSeconds(5));
    }

    @Test
    void postsTheShareLinkAndBlocksMentionsFromTitles() {
        notifier(null).announce(RELEASE);

        assertThat(requests).containsExactly("POST /api/webhooks/123/" + TOKEN + "?wait=true application/json");
        JsonNode body = json.readTree(bodies.getFirst());
        String content = body.path("content").asString();
        assertThat(content)
                .startsWith("📖 Nuevo capítulo de **El Legado de la Luz** · Libro uno\n")
                .contains("## El \\*despertar\\* @everyone\n")
                .endsWith("https://avuuna.test/share/saga/libro-1/el-despertar");
        assertThat(body.path("allowed_mentions").path("parse").size()).isZero();
        assertThat(body.path("allowed_mentions").has("roles")).isFalse();
    }

    @Test
    void mentionsOnlyTheConfiguredRole() {
        notifier("987654321").announce(RELEASE);

        JsonNode body = json.readTree(bodies.getFirst());
        assertThat(body.path("content").asString()).startsWith("<@&987654321> ");
        assertThat(body.path("allowed_mentions").path("roles").get(0).asString()).isEqualTo("987654321");
        assertThat(body.path("allowed_mentions").path("parse").size()).isZero();
    }

    @Test
    void rejectedWebhookFailsWithoutLeakingItsUrl() {
        status = 404;

        assertThatThrownBy(() -> notifier(null).announce(RELEASE))
                .isInstanceOf(AnnouncementFailedException.class)
                .satisfies(e -> assertThat(String.join(" ", ((AnnouncementFailedException) e).getErrors().getFirst().details()))
                        .contains("HTTP 404").doesNotContain(TOKEN))
                .hasMessageNotContaining(TOKEN);
    }

    @Test
    void unreachableWebhookFailsWithoutLeakingItsUrl() {
        DiscordChapterNotifier notifier = notifier(null);
        server.stop(0);

        assertThatThrownBy(() -> notifier.announce(RELEASE))
                .isInstanceOf(AnnouncementFailedException.class)
                .hasMessageNotContaining(TOKEN);
    }

    @Test
    void propertiesAcceptOnlyDiscordWebhooksAndHideTheUrl() {
        DiscordProperties ok = new DiscordProperties(" https://discord.com/api/webhooks/123/" + TOKEN + " ", "", null);
        assertThat(ok.configured()).isTrue();
        assertThat(ok.chaptersRoleId()).isNull();
        assertThat(ok.timeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(ok.toString()).doesNotContain(TOKEN);
        assertThat(new DiscordProperties("", null, null).configured()).isFalse();
        assertThat(new DiscordChapterNotifier(new DiscordProperties(null, null, null), "https://x.test")
                .isConfigured()).isFalse();

        assertThatThrownBy(() -> new DiscordProperties("https://evil.test/api/webhooks/123/" + TOKEN, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageNotContaining(TOKEN);
        assertThatThrownBy(() -> new DiscordProperties(null, "lectores", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void escapesDiscordMarkdown() {
        assertThat(DiscordChapterNotifier.escape("a_b*c~d`e|f>g\nh")).isEqualTo("a\\_b\\*c\\~d\\`e\\|f\\>g h");
    }
}

package co.com.canalavuuna.twitch;

import co.com.canalavuuna.model.twitch.TwitchStream;
import co.com.canalavuuna.model.twitch.TwitchUser;
import co.com.canalavuuna.model.twitch.clip.TwitchClip;
import co.com.canalavuuna.model.twitch.exceptions.TwitchRequestFailedException;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Contra un servidor HTTP local que imita Twitch (token de aplicacion y Helix). */
class TwitchHelixClientTest {

    private static final String SECRET = "app-s3cr3t";

    private HttpServer server;
    private final List<String> requests = new ArrayList<>();
    private final List<String> bodies = new ArrayList<>();
    private final List<String> authorizations = new ArrayList<>();
    /** Respuestas por "METODO ruta" (sin query); varias se dan en orden y la ultima se repite. */
    private final Map<String, Deque<Reply>> replies = new HashMap<>();
    private int tokens;
    private final JsonMapper json = JsonMapper.builder().build();

    private record Reply(int status, String body) {
    }

    private void reply(String key, int status, String body) {
        replies.computeIfAbsent(key, k -> new ArrayDeque<>()).add(new Reply(status, body));
    }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String key = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            authorizations.add(String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Reply reply;
            if (key.equals("POST /oauth2/token")) {
                tokens++;
                reply = new Reply(200, "{\"access_token\":\"tok" + tokens + "\",\"expires_in\":5000000}");
            } else {
                Deque<Reply> queue = replies.getOrDefault(key, new ArrayDeque<>(List.of(new Reply(404, ""))));
                reply = queue.size() > 1 ? queue.poll() : queue.peek();
            }
            byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(reply.status(), bytes.length == 0 ? -1 : bytes.length);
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

    private TwitchHelixClient client() {
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        return new TwitchHelixClient(new TwitchProperties("abc123", SECRET, Duration.ofSeconds(5)),
                "https://avuuna.test/", base, base + "/helix");
    }

    @Test
    void findsUsersWithAnAppTokenRequestedOnce() {
        reply("GET /helix/users", 200, "{\"data\":[{\"id\":\"42\",\"login\":\"nailuj_\",\"display_name\":\"Nailuj_\"}]}");
        TwitchHelixClient client = client();

        assertThat(client.findUser("nailuj_")).contains(new TwitchUser("42", "nailuj_", "Nailuj_"));
        assertThat(client.findUser("nailuj_")).isPresent();

        assertThat(tokens).isEqualTo(1);
        assertThat(bodies.getFirst()).contains("grant_type=client_credentials").contains("client_secret=" + SECRET);
        assertThat(requests.getFirst()).isEqualTo("POST /oauth2/token");
        assertThat(requests.get(1)).isEqualTo("GET /helix/users?login=nailuj_");
        assertThat(authorizations.get(1)).isEqualTo("Bearer tok1");
    }

    @Test
    void clipsFollowThePaginationCursorAndDropInvalidOnes() {
        reply("GET /helix/clips", 200, """
                {"data":[{"id":"Funny-Clip_1","title":"Risas","creator_name":"fan","view_count":120,"duration":28.5,
                "created_at":"2026-05-01T10:00:00Z","thumbnail_url":"https://static-cdn.jtvnw.net/clip-480x272.jpg"},
                {"id":"../hack","title":"x","created_at":"2026-05-01T10:00:00Z"},
                {"id":"NoDate","title":"x","created_at":""}],
                "pagination":{"cursor":"page2"}}""");
        reply("GET /helix/clips", 200, """
                {"data":[{"id":"Second","title":"Otro","creator_name":"","view_count":3,"duration":10,
                "created_at":"2026-05-02T10:00:00Z","thumbnail_url":"https://evil.example/x.jpg"}],
                "pagination":{}}""");
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-06-01T00:00:00Z");

        List<TwitchClip> clips = client().clips("42", from, to);

        assertThat(clips).containsExactly(
                new TwitchClip("Funny-Clip_1", "Risas", "fan", 120, 28.5, Instant.parse("2026-05-01T10:00:00Z"),
                        "https://static-cdn.jtvnw.net/clip-480x272.jpg", false),
                new TwitchClip("Second", "Otro", null, 3, 10, Instant.parse("2026-05-02T10:00:00Z"), null, false));
        assertThat(requests.get(1)).isEqualTo("GET /helix/clips?broadcaster_id=42&first=100"
                + "&started_at=2026-01-01T00%3A00%3A00Z&ended_at=2026-06-01T00%3A00%3A00Z");
        assertThat(requests.get(2)).endsWith("&after=page2");
        assertThat(requests).hasSize(3);
    }

    @Test
    void onlyHttpsTwitchThumbnailsAreKept() {
        assertThat(TwitchHelixClient.twitchImage("https://clips-media-assets2.twitch.tv/a.jpg")).isNotNull();
        assertThat(TwitchHelixClient.twitchImage("http://static-cdn.jtvnw.net/a.jpg")).isNull();
        assertThat(TwitchHelixClient.twitchImage("https://static-cdn.jtvnw.net.evil.example/a.jpg")).isNull();
        assertThat(TwitchHelixClient.twitchImage("no es url")).isNull();
    }

    @Test
    void streamsBringViewersStartAndAFreshThumbnail() {
        reply("GET /helix/streams", 200, """
                {"data":[{"id":"st1","title":"Conociendo Praga","game_name":"IRL","viewer_count":7,
                "started_at":"2026-12-14T17:40:00Z",
                "thumbnail_url":"https://static-cdn.jtvnw.net/previews-ttv/live_user_nailuj-{width}x{height}.jpg"}]}""");
        reply("GET /helix/users", 200, """
                {"data":[{"id":"42","login":"nailuj_","display_name":"Nailuj_",
                "profile_image_url":"https://static-cdn.jtvnw.net/jtv_user_pictures/a.png"}]}""");
        TwitchHelixClient client = client();

        TwitchStream stream = client.currentStream("42").orElseThrow();

        assertThat(stream.viewerCount()).isEqualTo(7L);
        assertThat(stream.startedAt()).isEqualTo(Instant.parse("2026-12-14T17:40:00Z"));
        assertThat(stream.thumbnailUrl())
                .startsWith("https://static-cdn.jtvnw.net/previews-ttv/live_user_nailuj-1280x720.jpg?t=");
        assertThat(client.findUser("nailuj_").orElseThrow().profileImageUrl())
                .isEqualTo("https://static-cdn.jtvnw.net/jtv_user_pictures/a.png");
    }

    @Test
    void unknownUserIsEmpty() {
        reply("GET /helix/users", 200, "{\"data\":[]}");
        assertThat(client().findUser("nadie")).isEmpty();
    }

    @Test
    void expiredTokenIsRenewedOnce() {
        reply("GET /helix/streams", 401, "{\"message\":\"Invalid OAuth token\"}");
        reply("GET /helix/streams", 200, "{\"data\":[{\"id\":\"st1\",\"title\":\"Hola\",\"game_name\":\"\"}]}");

        assertThat(client().currentStream("42")).contains(new TwitchStream("st1", "Hola", null));
        assertThat(tokens).isEqualTo(2);
    }

    @Test
    void subscribesToStreamOnlineWithTheCallbackAndSecret() {
        reply("POST /helix/eventsub/subscriptions", 202,
                "{\"data\":[{\"id\":\"sub-1\",\"status\":\"webhook_callback_verification_pending\"}]}");

        assertThat(client().subscribeToStreamOnline("42", "s3cr3t-of-the-subscription")).isEqualTo("sub-1");

        JsonNode body = json.readTree(bodies.get(1));
        assertThat(body.path("type").asString()).isEqualTo("stream.online");
        assertThat(body.path("version").asString()).isEqualTo("1");
        assertThat(body.path("condition").path("broadcaster_user_id").asString()).isEqualTo("42");
        assertThat(body.path("transport").path("callback").asString())
                .isEqualTo("https://avuuna.test/api/public/twitch/eventsub");
        assertThat(body.path("transport").path("secret").asString()).isEqualTo("s3cr3t-of-the-subscription");
    }

    @Test
    void existingSubscriptionIsReplaced() {
        reply("POST /helix/eventsub/subscriptions", 409, "{\"message\":\"subscription already exists\"}");
        reply("POST /helix/eventsub/subscriptions", 202, "{\"data\":[{\"id\":\"sub-2\"}]}");
        reply("GET /helix/eventsub/subscriptions", 200, """
                {"data":[
                 {"id":"old","condition":{"broadcaster_user_id":"42"},
                  "transport":{"callback":"https://avuuna.test/api/public/twitch/eventsub"}},
                 {"id":"other-app","condition":{"broadcaster_user_id":"42"},
                  "transport":{"callback":"https://otro.test/hook"}}]}""");
        reply("DELETE /helix/eventsub/subscriptions", 204, "");

        assertThat(client().subscribeToStreamOnline("42", "s")).isEqualTo("sub-2");
        assertThat(requests).contains("DELETE /helix/eventsub/subscriptions?id=old")
                .doesNotContain("DELETE /helix/eventsub/subscriptions?id=other-app");
    }

    @Test
    void readsTheSubscriptionStatusAndUnsubscribes() {
        reply("GET /helix/eventsub/subscriptions", 200, "{\"data\":[{\"id\":\"sub-1\",\"status\":\"enabled\"}]}");
        reply("DELETE /helix/eventsub/subscriptions", 404, "");
        TwitchHelixClient client = client();

        assertThat(client.subscriptionStatus("sub-1")).contains("enabled");
        assertThat(requests).contains("GET /helix/eventsub/subscriptions?subscription_id=sub-1");
        client.unsubscribe("sub-1");   // 404: ya no existia

        replies.clear();
        reply("GET /helix/eventsub/subscriptions", 200, "{\"data\":[]}");
        assertThat(client.subscriptionStatus("sub-1")).isEqualTo(Optional.empty());
    }

    @Test
    void offlineChannelHasNoStream() {
        reply("GET /helix/streams", 200, "{\"data\":[]}");
        assertThat(client().currentStream("42")).isEmpty();
    }

    @Test
    void errorsNeverIncludeTheSecretOrToken() {
        reply("GET /helix/users", 500, "{\"message\":\"boom\"}");

        assertThatThrownBy(() -> client().findUser("x"))
                .isInstanceOf(TwitchRequestFailedException.class)
                .hasMessageNotContaining(SECRET)
                .satisfies(e -> assertThat(((TwitchRequestFailedException) e).getDetail())
                        .contains("HTTP 500").doesNotContain(SECRET).doesNotContain("tok1"));

        TwitchHelixClient client = client();
        server.stop(0);
        assertThatThrownBy(() -> client.currentStream("42")).isInstanceOf(TwitchRequestFailedException.class)
                .hasNoCause();
    }

    @Test
    void propertiesHideTheSecretAndValidateTheClientId() {
        TwitchProperties properties = new TwitchProperties(" abc ", SECRET, null);
        assertThat(properties.configured()).isTrue();
        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(properties.toString()).doesNotContain(SECRET);
        assertThat(new TwitchProperties("abc", " ", null).configured()).isFalse();
        assertThat(new TwitchProperties(null, null, null).configured()).isFalse();
        assertThatThrownBy(() -> new TwitchProperties("abc\r\nX-Evil: 1", SECRET, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

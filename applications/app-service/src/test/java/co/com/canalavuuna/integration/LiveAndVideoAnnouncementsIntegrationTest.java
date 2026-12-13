package co.com.canalavuuna.integration;

import co.com.canalavuuna.MainApplication;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordMessage;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.gateways.DiscordChannelRepository;
import co.com.canalavuuna.model.discord.gateways.DiscordClient;
import co.com.canalavuuna.model.twitch.TwitchStream;
import co.com.canalavuuna.model.twitch.TwitchUser;
import co.com.canalavuuna.model.twitch.gateways.TwitchClient;
import co.com.canalavuuna.model.youtube.ChannelSnapshot;
import co.com.canalavuuna.model.youtube.LiveStatus;
import co.com.canalavuuna.model.youtube.UploadState;
import co.com.canalavuuna.model.youtube.gateways.YoutubeChannelSource;
import co.com.canalavuuna.usecase.admin.AuthenticateAdminUseCase;
import co.com.canalavuuna.usecase.youtube.AnnounceYoutubeUploadsUseCase;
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

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Directos de Twitch (panel + avisos EventSub firmados) y videos de YouTube, de punta a punta contra Postgres, con
 * Discord, Twitch y la API de YouTube simulados. Necesita Docker.
 */
@EnabledIf(value = "dockerAvailable", disabledReason = "Docker is not available")
@SpringBootTest(classes = {MainApplication.class, LiveAndVideoAnnouncementsIntegrationTest.Fakes.class},
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "auth.jwt.secret=integration-test-secret-0123456789abcdef",
                "app.admin.allowed-github-ids=1001",
                "app.frontend-url=http://front.test",
                "app.cors.allowed-origins=http://front.test",
                "app.discord.announcements-enabled=false",
                "app.youtube.announcements-enabled=false",
                "app.youtube.sync-enabled=false",
                "app.twitch.reconcile-initial-delay=PT1H",
                "app.twitch.announce-delay=PT0S",
                "app.twitch.retry-delay=PT0.1S",
                "spring.security.oauth2.client.registration.github.client-id=test-client-id",
                "spring.security.oauth2.client.registration.github.client-secret=test-client-secret"
        })
class LiveAndVideoAnnouncementsIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    private static final String ORIGIN = "http://front.test";
    private static final String EVENTSUB = "/api/public/twitch/eventsub";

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

    @TestConfiguration
    static class Fakes {
        static final List<String> discord = Collections.synchronizedList(new ArrayList<>());
        static final List<String> twitch = Collections.synchronizedList(new ArrayList<>());
        static final Map<String, UploadState> uploads = Collections.synchronizedMap(new LinkedHashMap<>());
        static volatile int discordFailures;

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
                    return "https://discord.test/?state=" + state;
                }

                @Override
                public DiscordChannel connect(String code, DiscordPurpose purpose, Instant now) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public void send(DiscordChannel channel, DiscordMessage message, boolean notify) {
                    if (discordFailures > 0) {
                        discordFailures--;
                        throw new co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException(
                                "HTTP 500", null);
                    }
                    discord.add(channel.purpose() + " " + message.mention() + " " + message.content());
                }

                @Override
                public void deleteWebhook(DiscordChannel channel) {
                    // Nada.
                }
            };
        }

        @Bean
        @Primary
        TwitchClient fakeTwitchClient() {
            return new TwitchClient() {
                @Override
                public boolean isConfigured() {
                    return true;
                }

                @Override
                public Optional<TwitchUser> findUser(String login) {
                    return Optional.of(new TwitchUser("4242", login, "Nailuj_"));
                }

                @Override
                public String subscribeToStreamOnline(String broadcasterId, String secret) {
                    twitch.add("subscribe " + broadcasterId);
                    return "sub-" + twitch.size();
                }

                @Override
                public Optional<String> subscriptionStatus(String subscriptionId) {
                    return Optional.of("webhook_callback_verification_pending");
                }

                @Override
                public void unsubscribe(String subscriptionId) {
                    twitch.add("unsubscribe " + subscriptionId);
                }

                @Override
                public Optional<TwitchStream> currentStream(String broadcasterId) {
                    return Optional.of(new TwitchStream("st-1", "Jugando algo", "Hades II"));
                }
            };
        }

        @Bean
        @Primary
        YoutubeChannelSource fakeYoutubeSource() {
            return new YoutubeChannelSource() {
                @Override
                public boolean isConfigured() {
                    return true;
                }

                @Override
                public String channelUrl() {
                    return "https://www.youtube.com/channel/UCtest";
                }

                @Override
                public ChannelSnapshot fetchChannel() {
                    return new ChannelSnapshot(List.of(), List.of());
                }

                @Override
                public List<String> latestUploadIds(int max) {
                    List<String> ids = new ArrayList<>(uploads.keySet());
                    Collections.reverse(ids);
                    return ids.subList(0, Math.min(max, ids.size()));
                }

                @Override
                public List<UploadState> fetchUploadStates(List<String> videoIds) {
                    return videoIds.stream().filter(uploads::containsKey).map(uploads::get).toList();
                }
            };
        }
    }

    @LocalServerPort
    int port;

    @Autowired
    AuthenticateAdminUseCase authenticateAdmin;

    @Autowired
    AnnounceYoutubeUploadsUseCase announceYoutube;

    @Autowired
    DiscordChannelRepository channels;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();
    private String session;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from discord.webhook");
        jdbc.update("delete from discord.message_template");
        jdbc.update("delete from twitch.subscription");
        jdbc.update("delete from youtube.upload_announcement");
        Fakes.discord.clear();
        Fakes.twitch.clear();
        Fakes.uploads.clear();
        Fakes.discordFailures = 0;
        session = "ca_session=" + authenticateAdmin.execute(new GithubProfile(1001, "avuuna", null, null))
                .accessToken().token();
    }

    private void connectDiscord(DiscordPurpose purpose) {
        channels.save(DiscordChannel.connected(purpose, String.valueOf(500 + purpose.ordinal()), "tok", "222", "333",
                "Avuuna", Instant.now()));
    }

    @Test
    void twitchLiveIsAnnouncedOnceFromASignedNotification() throws Exception {
        connectDiscord(DiscordPurpose.LIVE);
        assertThat(get("/api/admin/twitch", null).statusCode()).isEqualTo(401);
        assertThat(get("/api/admin/twitch", session).body()).contains("\"connected\":false");
        assertThat(write("PUT", "/api/admin/twitch/no%20valido").statusCode()).isEqualTo(400);

        HttpResponse<String> connected = write("PUT", "/api/admin/twitch/Nailuj_");
        assertThat(connected.statusCode()).isEqualTo(200);
        String secret = jdbc.queryForObject("select secret from twitch.subscription", String.class);
        assertThat(connected.body()).contains("\"login\":\"nailuj_\"").contains("\"connected\":true")
                .contains("\"status\":\"webhook_callback_verification_pending\"").doesNotContain(secret);
        assertThat(Fakes.twitch).containsExactly("subscribe 4242");

        // Twitch verifica el callback: responde el challenge tal cual.
        String verification = "{\"challenge\":\"pogchamp-kappa-360noscope\",\"subscription\":{\"id\":\"sub-1\","
                + "\"type\":\"stream.online\",\"status\":\"webhook_callback_verification_pending\"}}";
        HttpResponse<String> challenge = eventSub("webhook_callback_verification", verification, secret);
        assertThat(challenge.statusCode()).isEqualTo(200);
        assertThat(challenge.body()).isEqualTo("pogchamp-kappa-360noscope");
        assertThat(get("/api/admin/twitch", session).body()).contains("\"status\":\"enabled\"");

        // Firma incorrecta o aviso viejo: 403 y nada se anuncia.
        String online = "{\"subscription\":{\"id\":\"sub-1\",\"type\":\"stream.online\",\"status\":\"enabled\"},"
                + "\"event\":{\"id\":\"st-1\",\"broadcaster_user_id\":\"4242\",\"broadcaster_user_login\":\"nailuj_\","
                + "\"broadcaster_user_name\":\"Nailuj_\",\"type\":\"live\",\"started_at\":\"2026-12-12T15:00:00Z\"}}";
        assertThat(eventSub("notification", online, "otro-secreto").statusCode()).isEqualTo(403);
        assertThat(eventSub("notification", online, secret, Instant.now().minus(Duration.ofMinutes(11)))
                .statusCode()).isEqualTo(403);

        // Aviso valido (y repetido por Twitch): un solo anuncio, aunque Discord falle la primera vez.
        Fakes.discordFailures = 1;
        assertThat(eventSub("notification", online, secret).statusCode()).isEqualTo(204);
        assertThat(eventSub("notification", online, secret).statusCode()).isEqualTo(204);
        // El anuncio sale despues de responder a Twitch (con un reintento).
        for (int i = 0; i < 100 && Fakes.discord.isEmpty(); i++) {
            Thread.sleep(100);
        }
        Thread.sleep(300);
        assertThat(Fakes.discord).containsExactly("LIVE NONE 🔴 **Nailuj\\_** está en directo en Twitch\n"
                + "## Jugando algo\n🎮 Hades II\nhttps://www.twitch.tv/nailuj_");

        // Revocada: se ve en el panel; desconectar la borra.
        String revocation = "{\"subscription\":{\"id\":\"sub-1\",\"type\":\"stream.online\","
                + "\"status\":\"authorization_revoked\"}}";
        assertThat(eventSub("revocation", revocation, secret).statusCode()).isEqualTo(204);
        assertThat(get("/api/admin/twitch", session).body()).contains("\"status\":\"authorization_revoked\"")
                .contains("\"active\":false");
        assertThat(write("DELETE", "/api/admin/twitch").body()).contains("\"connected\":false");
        assertThat(Fakes.twitch).containsExactly("subscribe 4242", "unsubscribe sub-1");
        assertThat(eventSub("notification", online, secret).statusCode()).isEqualTo(403);
    }

    @Test
    void youtubeVideosShortsAndPremieresAreAnnouncedOnce() {
        connectDiscord(DiscordPurpose.YOUTUBE);
        Instant now = Instant.now();
        Fakes.uploads.put("viejo", new UploadState("viejo", "Viejo", now.minus(Duration.ofDays(9)), 600,
                LiveStatus.NONE, null));
        Fakes.uploads.put("estreno", new UploadState("estreno", "Mi estreno", now, 900, LiveStatus.UPCOMING,
                now.plus(Duration.ofHours(1))));

        // Primera pasada: solo registra.
        assertThat(announceYoutube.execute()).isZero();
        assertThat(jdbc.queryForList("select video_id || ':' || status from youtube.upload_announcement"
                + " order by video_id", String.class)).containsExactly("estreno:PENDING", "viejo:SKIPPED");

        Fakes.uploads.put("nuevo", new UploadState("nuevo", "Nuevo", now, 600, LiveStatus.NONE, null));
        Fakes.uploads.put("estreno", new UploadState("estreno", "Mi estreno", now, 900, LiveStatus.LIVE,
                now.plus(Duration.ofHours(1))));
        assertThat(announceYoutube.execute()).isEqualTo(2);
        assertThat(announceYoutube.execute()).isZero();

        assertThat(Fakes.discord).containsExactly(
                "YOUTUBE NONE 🎬 ¡El estreno ya empezó!\n## Mi estreno\nhttps://youtu.be/estreno",
                "YOUTUBE NONE 📺 ¡Nuevo video!\n## Nuevo\nhttps://youtu.be/nuevo");
        assertThat(jdbc.queryForList("select video_id from youtube.upload_announcement where status = 'ANNOUNCED'"
                + " order by video_id", String.class)).containsExactly("estreno", "nuevo");
    }

    private HttpResponse<String> eventSub(String type, String body, String secret) throws Exception {
        return eventSub(type, body, secret, Instant.now());
    }

    private HttpResponse<String> eventSub(String type, String body, String secret, Instant sentAt) throws Exception {
        String id = "msg-" + System.nanoTime();
        String timestamp = sentAt.toString();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = "sha256=" + HexFormat.of().formatHex(
                mac.doFinal((id + timestamp + body).getBytes(StandardCharsets.UTF_8)));
        HttpRequest request = HttpRequest.newBuilder(uri(EVENTSUB))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json")
                .header("Twitch-Eventsub-Message-Id", id)
                .header("Twitch-Eventsub-Message-Timestamp", timestamp)
                .header("Twitch-Eventsub-Message-Signature", signature)
                .header("Twitch-Eventsub-Message-Type", type)
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String cookie) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).GET();
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> write(String method, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .header("Cookie", session)
                .header("Origin", ORIGIN)
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}

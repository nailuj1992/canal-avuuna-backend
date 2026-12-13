package co.com.canalavuuna.youtube;

import co.com.canalavuuna.model.exception.TechnicalException;
import co.com.canalavuuna.model.youtube.ChannelSnapshot;
import co.com.canalavuuna.model.youtube.LiveStatus;
import co.com.canalavuuna.model.youtube.UploadState;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** La API de YouTube simulada con un servidor HTTP local: paginacion, directos, errores y la clave fuera de ellos. */
class YoutubeApiChannelSourceTest {

    private static final String KEY = "secret-api-key";

    private HttpServer server;
    private final Map<String, String> responses = new HashMap<>();
    private final List<String> requests = new ArrayList<>();
    private int status = 200;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String query = exchange.getRequestURI().getRawQuery();
            requests.add(exchange.getRequestURI().getPath() + "?" + query);
            String key = exchange.getRequestURI().getPath() + "|" + param(query, "playlistId") + "|"
                    + param(query, "pageToken");
            String body = responses.getOrDefault(key, responses.get(exchange.getRequestURI().getPath()));
            int code = body == null ? 404 : status;
            byte[] bytes = (body == null ? "{}" : body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(code, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private YoutubeApiChannelSource source() {
        String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/youtube/v3";
        return new YoutubeApiChannelSource(new YoutubeProperties(KEY, "UCchannel", base, base, Duration.ofSeconds(5)));
    }

    private static String param(String query, String name) {
        if (query == null) {
            return "";
        }
        for (String pair : query.split("&")) {
            if (pair.startsWith(name + "=")) {
                return pair.substring(name.length() + 1);
            }
        }
        return "";
    }

    private static String video(String id, String duration, String live) {
        return """
                {"id":"%s","snippet":{"title":"T %s","publishedAt":"2026-01-02T03:04:05Z","liveBroadcastContent":"%s",
                 "thumbnails":{"default":{"url":"https://i.ytimg.com/vi/%s/default.jpg"},
                               "medium":{"url":"https://i.ytimg.com/vi/%s/mqdefault.jpg"}}},
                 "contentDetails":{"duration":"%s"},"statistics":{"viewCount":"42"}}"""
                .formatted(id, id, live, id, id, duration);
    }

    @Test
    void readsUploadsAcrossPagesSkipsLiveAndReadsPlaylists() {
        responses.put("/youtube/v3/channels",
                "{\"items\":[{\"contentDetails\":{\"relatedPlaylists\":{\"uploads\":\"UUuploads\"}}}]}");
        responses.put("/youtube/v3/playlistItems|UUuploads|",
                "{\"items\":[{\"contentDetails\":{\"videoId\":\"aaaaaaaaaaa\"}}],\"nextPageToken\":\"p2\"}");
        responses.put("/youtube/v3/playlistItems|UUuploads|p2",
                "{\"items\":[{\"contentDetails\":{\"videoId\":\"bbbbbbbbbbb\"}},"
                        + "{\"contentDetails\":{\"videoId\":\"ccccccccccc\"}}]}");
        responses.put("/youtube/v3/videos", "{\"items\":[" + video("aaaaaaaaaaa", "PT1H2M3S", "none") + ","
                + video("bbbbbbbbbbb", "PT45S", "none") + "," + video("ccccccccccc", "P0D", "upcoming") + "]}");
        responses.put("/youtube/v3/playlists", "{\"items\":[{\"id\":\"PL1\",\"snippet\":{\"title\":\"Saga\","
                + "\"description\":\"d\",\"publishedAt\":\"2025-05-05T00:00:00Z\",\"thumbnails\":{}}},"
                + "{\"id\":\"PLgone\",\"snippet\":{\"title\":\"Gone\",\"publishedAt\":\"2025-05-05T00:00:00Z\"}}]}");
        responses.put("/youtube/v3/playlistItems|PL1|",
                "{\"items\":[{\"contentDetails\":{\"videoId\":\"bbbbbbbbbbb\"}},"
                        + "{\"contentDetails\":{\"videoId\":\"aaaaaaaaaaa\"}}]}");

        ChannelSnapshot snapshot = source().fetchChannel();

        assertThat(snapshot.videos()).extracting(v -> v.id()).containsExactly("aaaaaaaaaaa", "bbbbbbbbbbb");
        var first = snapshot.videos().getFirst();
        assertThat(first.durationSeconds()).isEqualTo(3723);
        assertThat(first.thumbnailUrl()).endsWith("/mqdefault.jpg");
        assertThat(first.viewCount()).isEqualTo(42L);
        assertThat(snapshot.playlists()).hasSize(2);
        assertThat(snapshot.playlists().getFirst().videoIds()).containsExactly("bbbbbbbbbbb", "aaaaaaaaaaa");
        assertThat(snapshot.playlists().get(1).videoIds()).isEmpty();   // 404: playlist borrada
        assertThat(requests).allMatch(r -> r.contains("key=" + KEY));
    }

    @Test
    void latestUploadsCostOneRequestAfterTheFirstAndReadLiveStatus() {
        responses.put("/youtube/v3/channels",
                "{\"items\":[{\"contentDetails\":{\"relatedPlaylists\":{\"uploads\":\"UUuploads\"}}}]}");
        responses.put("/youtube/v3/playlistItems|UUuploads|",
                "{\"items\":[{\"contentDetails\":{\"videoId\":\"ppppppppppp\"}},"
                        + "{\"contentDetails\":{\"videoId\":\"aaaaaaaaaaa\"}},"
                        + "{\"contentDetails\":{\"videoId\":\"aaaaaaaaaaa\"}}],\"nextPageToken\":\"p2\"}");
        responses.put("/youtube/v3/videos", """
                {"items":[
                 {"id":"ppppppppppp","status":{"privacyStatus":"public"},
                  "snippet":{"title":"Estreno","publishedAt":"2026-12-01T00:00:00Z","liveBroadcastContent":"upcoming"},
                  "contentDetails":{"duration":"PT12M"},
                  "liveStreamingDetails":{"scheduledStartTime":"2026-12-20T20:00:00Z"}},
                 {"id":"aaaaaaaaaaa","status":{"privacyStatus":"public"},
                  "snippet":{"title":"Video","publishedAt":"2026-12-02T00:00:00Z","liveBroadcastContent":"none"},
                  "contentDetails":{"duration":"PT45S"}},
                 {"id":"xxxxxxxxxxx","status":{"privacyStatus":"private"},
                  "snippet":{"title":"Privado","publishedAt":"2026-12-02T00:00:00Z","liveBroadcastContent":"none"},
                  "contentDetails":{"duration":"PT45S"}}]}""");
        YoutubeApiChannelSource source = source();

        assertThat(source.latestUploadIds(10)).containsExactly("ppppppppppp", "aaaaaaaaaaa");
        assertThat(source.latestUploadIds(10)).hasSize(2);
        assertThat(requests).filteredOn(r -> r.startsWith("/youtube/v3/channels")).hasSize(1);
        assertThat(requests).filteredOn(r -> r.startsWith("/youtube/v3/playlistItems"))
                .allMatch(r -> r.contains("maxResults=10") && !r.contains("pageToken"));

        var states = source.fetchUploadStates(List.of("ppppppppppp", "aaaaaaaaaaa", "xxxxxxxxxxx"));

        assertThat(states).hasSize(2);
        assertThat(states.getFirst()).isEqualTo(new UploadState("ppppppppppp", "Estreno",
                Instant.parse("2026-12-01T00:00:00Z"), 720, LiveStatus.UPCOMING,
                Instant.parse("2026-12-20T20:00:00Z")));
        assertThat(states.get(1).live()).isEqualTo(LiveStatus.NONE);
        assertThat(states.get(1).scheduledStart()).isNull();
        assertThat(requests).filteredOn(r -> r.startsWith("/youtube/v3/videos"))
                .allMatch(r -> r.contains("liveStreamingDetails") && r.contains("status"));
    }

    @Test
    void errorsNameTheReasonButNeverTheKey() {
        status = 403;
        responses.put("/youtube/v3/channels",
                "{\"error\":{\"errors\":[{\"reason\":\"quotaExceeded\"}]}}");

        assertThatThrownBy(() -> source().fetchChannel())
                .isInstanceOf(TechnicalException.class)
                .hasMessageContaining("quotaExceeded")
                .hasMessageNotContaining(KEY);
    }

    @Test
    void unknownChannelFails() {
        responses.put("/youtube/v3/channels", "{\"items\":[]}");

        assertThatThrownBy(() -> source().fetchChannel()).hasMessageContaining("not found");
    }

    @Test
    void parsesDurationsLeniently() {
        assertThat(YoutubeApiChannelSource.durationSeconds("PT4M13S")).isEqualTo(253);
        assertThat(YoutubeApiChannelSource.durationSeconds("P1DT1S")).isEqualTo(86401);
        assertThat(YoutubeApiChannelSource.durationSeconds("garbage")).isZero();
    }

    @Test
    void configurationNeedsKeyAndChannelAndHidesTheKey() {
        assertThat(new YoutubeProperties(" ", "UC", null, null, null).configured()).isFalse();
        assertThat(new YoutubeProperties(KEY, "UC", null, null, null).toString()).doesNotContain(KEY);
    }

    @Test
    void shortsAnswerIsReadFromTheStatusAndRedirect() {
        assertThat(YoutubeWebShortsDetector.interpret(200, "")).contains(true);
        assertThat(YoutubeWebShortsDetector.interpret(303, "https://www.youtube.com/watch?v=x")).contains(false);
        assertThat(YoutubeWebShortsDetector.interpret(302, "https://consent.youtube.com/m?x")).isEmpty();
        assertThat(YoutubeWebShortsDetector.interpret(500, "")).isEqualTo(Optional.empty());
    }
}

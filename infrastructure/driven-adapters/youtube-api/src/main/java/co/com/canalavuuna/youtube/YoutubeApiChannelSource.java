package co.com.canalavuuna.youtube;

import co.com.canalavuuna.model.exception.TechnicalException;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.model.youtube.ChannelSnapshot;
import co.com.canalavuuna.model.youtube.LiveStatus;
import co.com.canalavuuna.model.youtube.Playlist;
import co.com.canalavuuna.model.youtube.UploadState;
import co.com.canalavuuna.model.youtube.VideoDetails;
import co.com.canalavuuna.model.youtube.gateways.YoutubeChannelSource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Lee el canal con la YouTube Data API v3 (solo datos publicos, con clave de API). Coste por sincronizacion: 1 unidad
 * por pagina de 50 elementos, unas decenas en total frente a las 10 000 diarias gratuitas.
 *
 * <p>La clave va en la URL (asi lo exige la API): los errores nunca incluyen la URL, solo el recurso y el estado.
 */
@Component
public class YoutubeApiChannelSource implements YoutubeChannelSource {

    private static final int PAGE_SIZE = 50;
    /** Tope de paginas por listado: 100 x 50 = 5000 elementos, de sobra; evita un bucle si la API repite tokens. */
    private static final int MAX_PAGES = 100;
    private static final int MAX_TITLE = 200;
    private static final int MAX_DESCRIPTION = 5000;

    private final YoutubeProperties properties;
    private final HttpClient http;
    private final JsonMapper json = JsonMapper.builder().build();
    /** La lista de subidas de un canal no cambia: se pide una vez (el job de anuncios la usa cada pocos minutos). */
    private final AtomicReference<String> uploadsPlaylist = new AtomicReference<>();

    public YoutubeApiChannelSource(YoutubeProperties properties) {
        this.properties = properties;
        this.http = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    }

    @Override
    public boolean isConfigured() {
        return properties.configured();
    }

    @Override
    public String channelUrl() {
        return properties.channelId() == null ? null : "https://www.youtube.com/channel/" + properties.channelId();
    }

    @Override
    public ChannelSnapshot fetchChannel() {
        String uploads = uploadsPlaylistId();
        List<String> uploadIds = new ArrayList<>();
        forEachItem("playlistItems", Map.of("part", "contentDetails", "playlistId", uploads),
                item -> uploadIds.add(item.path("contentDetails").path("videoId").asString()));
        List<VideoDetails> videos = fetchVideos(uploadIds.stream().distinct().toList());
        return new ChannelSnapshot(videos, fetchPlaylists());
    }

    /** Coste: 1 unidad. */
    @Override
    public List<String> latestUploadIds(int max) {
        String uploads = uploadsPlaylist.get();
        if (uploads == null) {
            uploads = uploadsPlaylistId();
            uploadsPlaylist.set(uploads);
        }
        Map<String, String> query = Map.of("part", "contentDetails", "playlistId", uploads,
                "maxResults", String.valueOf(Math.clamp(max, 1, PAGE_SIZE)));
        Optional<JsonNode> page = get("playlistItems", query);
        if (page.isEmpty()) {
            // La lista no existe: el id guardado ya no vale (otro canal configurado); se vuelve a pedir.
            uploadsPlaylist.set(null);
            return List.of();
        }
        List<String> ids = new ArrayList<>();
        for (JsonNode item : page.get().path("items")) {
            String id = item.path("contentDetails").path("videoId").asString("");
            if (!id.isBlank() && !ids.contains(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    /** Coste: 1 unidad por cada 50 videos. */
    @Override
    public List<UploadState> fetchUploadStates(List<String> videoIds) {
        List<UploadState> states = new ArrayList<>(videoIds.size());
        for (int from = 0; from < videoIds.size(); from += PAGE_SIZE) {
            String batch = String.join(",", videoIds.subList(from, Math.min(from + PAGE_SIZE, videoIds.size())));
            Optional<JsonNode> page = get("videos", Map.of("part", "snippet,contentDetails,liveStreamingDetails,status",
                    "id", batch, "maxResults", String.valueOf(PAGE_SIZE)));
            page.ifPresent(p -> p.path("items").forEach(item -> toUploadState(item).ifPresent(states::add)));
        }
        return states;
    }

    /** Solo los publicos: un video privado o sin listar no se anuncia. */
    static Optional<UploadState> toUploadState(JsonNode item) {
        if (!"public".equals(item.path("status").path("privacyStatus").asString(""))) {
            return Optional.empty();
        }
        JsonNode snippet = item.path("snippet");
        LiveStatus live = switch (snippet.path("liveBroadcastContent").asString("none")) {
            case "live" -> LiveStatus.LIVE;
            case "upcoming" -> LiveStatus.UPCOMING;
            default -> LiveStatus.NONE;
        };
        return Optional.of(new UploadState(
                item.path("id").asString(),
                truncate(snippet.path("title").asString(""), MAX_TITLE),
                instant(snippet.path("publishedAt").asString("")),
                durationSeconds(item.path("contentDetails").path("duration").asString("")),
                live,
                instant(item.path("liveStreamingDetails").path("scheduledStartTime").asString(""))));
    }

    private static Instant instant(String value) {
        try {
            return value.isBlank() ? null : Instant.parse(value);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String uploadsPlaylistId() {
        JsonNode items = get("channels", Map.of("part", "contentDetails", "id", properties.channelId()))
                .orElseThrow(() -> failure("channels", "channel not found"))
                .path("items");
        String uploads = items.path(0).path("contentDetails").path("relatedPlaylists").path("uploads").asString("");
        if (uploads.isBlank()) {
            throw failure("channels", "channel " + properties.channelId() + " not found");
        }
        return uploads;
    }

    private List<VideoDetails> fetchVideos(List<String> ids) {
        List<VideoDetails> videos = new ArrayList<>(ids.size());
        for (int from = 0; from < ids.size(); from += PAGE_SIZE) {
            String batch = String.join(",", ids.subList(from, Math.min(from + PAGE_SIZE, ids.size())));
            JsonNode page = get("videos", Map.of("part", "snippet,contentDetails,statistics", "id", batch,
                    "maxResults", String.valueOf(PAGE_SIZE)))
                    .orElseThrow(() -> failure("videos", "not found"));
            for (JsonNode item : page.path("items")) {
                toVideo(item).ifPresent(videos::add);
            }
        }
        return videos;
    }

    /** Directos en curso o programados no son videos todavia: se omiten hasta que terminen. */
    static Optional<VideoDetails> toVideo(JsonNode item) {
        JsonNode snippet = item.path("snippet");
        String live = snippet.path("liveBroadcastContent").asString("none");
        if ("live".equals(live) || "upcoming".equals(live)) {
            return Optional.empty();
        }
        String viewCount = item.path("statistics").path("viewCount").asString("");
        return Optional.of(new VideoDetails(
                item.path("id").asString(),
                truncate(snippet.path("title").asString(""), MAX_TITLE),
                Instant.parse(snippet.path("publishedAt").asString()),
                durationSeconds(item.path("contentDetails").path("duration").asString("")),
                thumbnail(snippet.path("thumbnails")),
                viewCount.isBlank() ? null : Long.valueOf(viewCount)));
    }

    private List<Playlist> fetchPlaylists() {
        Map<String, JsonNode> playlists = new LinkedHashMap<>();
        forEachItem("playlists", Map.of("part", "snippet", "channelId", properties.channelId()),
                item -> playlists.put(item.path("id").asString(), item.path("snippet")));
        List<Playlist> result = new ArrayList<>(playlists.size());
        playlists.forEach((id, snippet) -> {
            List<String> videoIds = new ArrayList<>();
            // Una playlist borrada mientras se sincroniza responde 404: se trata como vacia.
            forEachItem("playlistItems", Map.of("part", "contentDetails", "playlistId", id),
                    item -> videoIds.add(item.path("contentDetails").path("videoId").asString()));
            result.add(new Playlist(id, truncate(snippet.path("title").asString(""), MAX_TITLE),
                    truncate(snippet.path("description").asString(""), MAX_DESCRIPTION),
                    thumbnail(snippet.path("thumbnails")),
                    Instant.parse(snippet.path("publishedAt").asString()), videoIds));
        });
        return result;
    }

    private void forEachItem(String resource, Map<String, String> params, Consumer<JsonNode> consumer) {
        String pageToken = null;
        for (int pageNumber = 0; pageNumber < MAX_PAGES; pageNumber++) {
            Map<String, String> query = new LinkedHashMap<>(params);
            query.put("maxResults", String.valueOf(PAGE_SIZE));
            if (pageToken != null) {
                query.put("pageToken", pageToken);
            }
            Optional<JsonNode> page = get(resource, query);
            if (page.isEmpty()) {
                return;
            }
            page.get().path("items").forEach(consumer);
            pageToken = page.get().path("nextPageToken").asString("");
            if (pageToken.isBlank()) {
                return;
            }
        }
    }

    /** GET a la API. Vacio si responde 404; cualquier otro error lanza una excepcion sin la URL (lleva la clave). */
    private Optional<JsonNode> get(String resource, Map<String, String> params) {
        StringBuilder url = new StringBuilder(properties.apiBaseUrl()).append('/').append(resource).append('?');
        params.forEach((k, v) -> url.append(k).append('=').append(encode(v)).append('&'));
        url.append("key=").append(encode(properties.apiKey()));
        HttpRequest request = HttpRequest.newBuilder(URI.create(url.toString()))
                .timeout(properties.timeout())
                .header("Accept", "application/json")
                .GET().build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw failure(resource, "connection error (" + e.getClass().getSimpleName() + ")");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failure(resource, "interrupted");
        }
        if (response.statusCode() == 404) {
            return Optional.empty();
        }
        if (response.statusCode() != 200) {
            throw failure(resource, "HTTP " + response.statusCode() + reason(response.body()));
        }
        return Optional.of(json.readTree(response.body()));
    }

    /** El motivo que da Google (quotaExceeded, keyInvalid, ...), que es lo util para corregir la configuracion. */
    private String reason(String body) {
        try {
            String reason = json.readTree(body).path("error").path("errors").path(0).path("reason").asString("");
            return reason.isBlank() ? "" : " (" + reason + ")";
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static TechnicalException failure(String resource, String detail) {
        return new TechnicalException("YouTube API " + resource + ": " + detail,
                MessagesEnum.INTEGRATION_ERROR.getOperationCode(), MessagesEnum.INTEGRATION_ERROR.getCode());
    }

    /** Duracion ISO-8601 de YouTube ("PT4M13S", "P1DT2H"). 0 si no se entiende. */
    static int durationSeconds(String iso) {
        try {
            return (int) Math.min(Duration.parse(iso).toSeconds(), Integer.MAX_VALUE);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** La miniatura mediana (320x180, sin bandas negras); si falta, la mejor que haya. */
    static String thumbnail(JsonNode thumbnails) {
        for (String size : List.of("medium", "high", "standard", "default")) {
            String url = thumbnails.path(size).path("url").asString("");
            if (!url.isBlank()) {
                return url;
            }
        }
        return null;
    }

    private static String truncate(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}

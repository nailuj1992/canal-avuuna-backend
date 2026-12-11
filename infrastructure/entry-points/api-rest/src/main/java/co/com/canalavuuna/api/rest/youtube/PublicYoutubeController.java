package co.com.canalavuuna.api.rest.youtube;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.youtube.dto.CatalogInfoResponse;
import co.com.canalavuuna.api.rest.youtube.dto.PageResponse;
import co.com.canalavuuna.api.rest.youtube.dto.PlaylistDetailResponse;
import co.com.canalavuuna.api.rest.youtube.dto.PlaylistResponse;
import co.com.canalavuuna.api.rest.youtube.dto.VideoResponse;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.model.youtube.VideoKind;
import co.com.canalavuuna.model.youtube.exceptions.PlaylistNotFoundException;
import co.com.canalavuuna.usecase.youtube.GetCatalogInfoUseCase;
import co.com.canalavuuna.usecase.youtube.GetPlaylistUseCase;
import co.com.canalavuuna.usecase.youtube.ListPlaylistsUseCase;
import co.com.canalavuuna.usecase.youtube.ListVideosUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.regex.Pattern;

/** Catalogo publico de YouTube (copia local, se actualiza al sincronizar). */
@RestController
@RequestMapping("/api/public")
public class PublicYoutubeController {

    private static final Pattern PLAYLIST_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    // El catalogo cambia como mucho unas veces al dia.
    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic();

    private final GetCatalogInfoUseCase catalogInfo;
    private final ListVideosUseCase listVideos;
    private final ListPlaylistsUseCase listPlaylists;
    private final GetPlaylistUseCase getPlaylist;

    public PublicYoutubeController(GetCatalogInfoUseCase catalogInfo, ListVideosUseCase listVideos,
                                   ListPlaylistsUseCase listPlaylists, GetPlaylistUseCase getPlaylist) {
        this.catalogInfo = catalogInfo;
        this.listVideos = listVideos;
        this.listPlaylists = listPlaylists;
        this.getPlaylist = getPlaylist;
    }

    @GetMapping("/youtube")
    public ResponseEntity<ResponseBuilder> info() {
        return cached(ResponseBuilder.success(CatalogInfoResponse.from(catalogInfo.execute()),
                MessagesEnum.VIDEOS_FETCHED));
    }

    /**
     * @param kind  {@code video} (por defecto) o {@code short}
     * @param order {@code newest} (por defecto) u {@code oldest}
     */
    @GetMapping("/videos")
    public ResponseEntity<ResponseBuilder> videos(@RequestParam(name = "kind", defaultValue = "video") String kind,
                                                  @RequestParam(name = "order", defaultValue = "newest") String order,
                                                  @RequestParam(name = "page", defaultValue = "0") String page,
                                                  @RequestParam(name = "size", defaultValue = "24") String size) {
        VideoKind videoKind = "short".equalsIgnoreCase(kind) ? VideoKind.SHORT : VideoKind.VIDEO;
        var result = listVideos.execute(videoKind, !"oldest".equalsIgnoreCase(order), toInt(page, 0),
                toInt(size, 24));
        return cached(ResponseBuilder.success(PageResponse.from(result.map(VideoResponse::from)),
                MessagesEnum.VIDEOS_FETCHED));
    }

    @GetMapping("/playlists")
    public ResponseEntity<ResponseBuilder> playlists() {
        return cached(ResponseBuilder.success(listPlaylists.execute().stream().map(PlaylistResponse::from).toList(),
                MessagesEnum.PLAYLISTS_FETCHED));
    }

    @GetMapping("/playlists/{playlistId}")
    public ResponseEntity<ResponseBuilder> playlist(@PathVariable("playlistId") String playlistId) {
        if (!PLAYLIST_ID.matcher(playlistId).matches()) {
            throw new PlaylistNotFoundException();
        }
        return cached(ResponseBuilder.success(PlaylistDetailResponse.from(getPlaylist.execute(playlistId)),
                MessagesEnum.PLAYLISTS_FETCHED));
    }

    /** Parametros de pagina como texto: un valor invalido usa el de por defecto en vez de responder 500. */
    private static int toInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.strip());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static ResponseEntity<ResponseBuilder> cached(ResponseEntity<ResponseBuilder> response) {
        return ResponseEntity.status(response.getStatusCode()).cacheControl(CACHE).body(response.getBody());
    }
}

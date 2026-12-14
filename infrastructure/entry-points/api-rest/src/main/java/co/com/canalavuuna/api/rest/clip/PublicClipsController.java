package co.com.canalavuuna.api.rest.clip;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.clip.dto.ClipResponse;
import co.com.canalavuuna.api.rest.clip.dto.ClipsInfoResponse;
import co.com.canalavuuna.api.rest.youtube.dto.PageResponse;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.model.twitch.clip.ClipOrder;
import co.com.canalavuuna.usecase.twitch.BrowseTwitchClipsUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/** Clips publicos de Twitch (copia local, sin los ocultos). */
@RestController
@RequestMapping("/api/public/clips")
public class PublicClipsController {

    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic();

    private final BrowseTwitchClipsUseCase clips;

    public PublicClipsController(BrowseTwitchClipsUseCase clips) {
        this.clips = clips;
    }

    @GetMapping("/info")
    public ResponseEntity<ResponseBuilder> info() {
        return cached(ResponseBuilder.success(ClipsInfoResponse.from(clips.info()), MessagesEnum.CLIPS_FETCHED));
    }

    /** @param order {@code popular} (por defecto: mas vistos) o {@code recent} */
    @GetMapping
    public ResponseEntity<ResponseBuilder> list(@RequestParam(name = "order", defaultValue = "popular") String order,
                                                @RequestParam(name = "page", defaultValue = "0") String page,
                                                @RequestParam(name = "size", defaultValue = "24") String size) {
        var result = clips.list(ClipOrder.parse(order), toInt(page, 0), toInt(size, 24));
        return cached(ResponseBuilder.success(PageResponse.from(result.map(ClipResponse::from)),
                MessagesEnum.CLIPS_FETCHED));
    }

    static int toInt(String value, int fallback) {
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

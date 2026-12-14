package co.com.canalavuuna.api.rest.clip;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.clip.dto.ClipResponse;
import co.com.canalavuuna.api.rest.clip.dto.ClipVisibilityRequest;
import co.com.canalavuuna.api.rest.clip.dto.ClipsStatusResponse;
import co.com.canalavuuna.api.rest.youtube.dto.PageResponse;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.model.twitch.clip.ClipOrder;
import co.com.canalavuuna.usecase.twitch.ManageTwitchClipsUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Clips de Twitch desde el panel: canal, sincronizacion y ocultar. */
@RestController
@RequestMapping("/api/admin/clips")
public class AdminClipsController {

    private final ManageTwitchClipsUseCase clips;

    public AdminClipsController(ManageTwitchClipsUseCase clips) {
        this.clips = clips;
    }

    @GetMapping("/status")
    public ResponseEntity<ResponseBuilder> status() {
        return ResponseBuilder.success(ClipsStatusResponse.from(clips.status()), MessagesEnum.CLIPS_STATUS_FETCHED);
    }

    /** {@code login}: el nombre del canal como aparece en twitch.tv/nombre. Sincroniza al conectar. */
    @PutMapping("/channel/{login}")
    public ResponseEntity<ResponseBuilder> connect(@PathVariable("login") String login) {
        return ResponseBuilder.success(ClipsStatusResponse.from(clips.connect(login)),
                MessagesEnum.CLIPS_CHANNEL_CONNECTED);
    }

    @DeleteMapping("/channel")
    public ResponseEntity<ResponseBuilder> disconnect() {
        return ResponseBuilder.success(ClipsStatusResponse.from(clips.disconnect()),
                MessagesEnum.CLIPS_CHANNEL_DISCONNECTED);
    }

    /** Sincroniza en la peticion (unos segundos). */
    @PostMapping("/sync")
    public ResponseEntity<ResponseBuilder> sync() {
        return ResponseBuilder.success(ClipsStatusResponse.from(clips.syncNow()), MessagesEnum.CLIPS_SYNCED);
    }

    /** Todos, tambien los ocultos. */
    @GetMapping
    public ResponseEntity<ResponseBuilder> list(@RequestParam(name = "order", defaultValue = "popular") String order,
                                                @RequestParam(name = "page", defaultValue = "0") String page,
                                                @RequestParam(name = "size", defaultValue = "24") String size) {
        var result = clips.list(ClipOrder.parse(order), PublicClipsController.toInt(page, 0),
                PublicClipsController.toInt(size, 24));
        return ResponseBuilder.success(PageResponse.from(result.map(ClipResponse::from)), MessagesEnum.CLIPS_FETCHED);
    }

    @PutMapping("/{clipId}/hidden")
    public ResponseEntity<ResponseBuilder> setHidden(@PathVariable("clipId") String clipId,
                                                     @RequestBody ClipVisibilityRequest request) {
        clips.setHidden(clipId, request.hidden());
        return ResponseBuilder.success(ClipsStatusResponse.from(clips.status()), MessagesEnum.CLIP_VISIBILITY_UPDATED);
    }
}

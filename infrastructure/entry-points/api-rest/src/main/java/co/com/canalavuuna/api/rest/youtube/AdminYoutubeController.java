package co.com.canalavuuna.api.rest.youtube;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.youtube.dto.SyncRunResponse;
import co.com.canalavuuna.api.rest.youtube.dto.YoutubeStatusResponse;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.usecase.youtube.GetYoutubeStatusUseCase;
import co.com.canalavuuna.usecase.youtube.RequestYoutubeSyncUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sincronizacion con YouTube desde el panel. */
@RestController
@RequestMapping("/api/admin/youtube")
public class AdminYoutubeController {

    private final GetYoutubeStatusUseCase status;
    private final RequestYoutubeSyncUseCase requestSync;

    public AdminYoutubeController(GetYoutubeStatusUseCase status, RequestYoutubeSyncUseCase requestSync) {
        this.status = status;
        this.requestSync = requestSync;
    }

    @GetMapping("/status")
    public ResponseEntity<ResponseBuilder> status() {
        return ResponseBuilder.success(YoutubeStatusResponse.from(status.execute()),
                MessagesEnum.YOUTUBE_STATUS_FETCHED);
    }

    /** 202: la corrida queda registrada y sigue en segundo plano; el panel consulta /status hasta que termine. */
    @PostMapping("/sync")
    public ResponseEntity<ResponseBuilder> sync() {
        return ResponseBuilder.success(SyncRunResponse.from(requestSync.execute()),
                MessagesEnum.YOUTUBE_SYNC_STARTED);
    }
}

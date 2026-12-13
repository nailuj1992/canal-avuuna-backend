package co.com.canalavuuna.api.rest.twitch;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.twitch.dto.TwitchStatusResponse;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.usecase.twitch.ManageTwitchLiveUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** El canal de Twitch cuyos directos se anuncian en Discord, desde el panel. */
@RestController
@RequestMapping("/api/admin/twitch")
public class AdminTwitchController {

    private final ManageTwitchLiveUseCase twitch;

    public AdminTwitchController(ManageTwitchLiveUseCase twitch) {
        this.twitch = twitch;
    }

    @GetMapping
    public ResponseEntity<ResponseBuilder> status() {
        return ResponseBuilder.success(TwitchStatusResponse.from(twitch.status()),
                MessagesEnum.TWITCH_STATUS_FETCHED);
    }

    /** {@code login}: el nombre del canal como aparece en twitch.tv/nombre. */
    @PutMapping("/{login}")
    public ResponseEntity<ResponseBuilder> connect(@PathVariable("login") String login) {
        twitch.connect(login);
        return ResponseBuilder.success(TwitchStatusResponse.from(twitch.status()), MessagesEnum.TWITCH_CONNECTED);
    }

    @DeleteMapping
    public ResponseEntity<ResponseBuilder> disconnect() {
        twitch.disconnect();
        return ResponseBuilder.success(TwitchStatusResponse.from(twitch.status()), MessagesEnum.TWITCH_DISCONNECTED);
    }
}

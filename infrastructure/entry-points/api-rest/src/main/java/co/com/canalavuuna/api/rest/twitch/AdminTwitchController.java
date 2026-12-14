package co.com.canalavuuna.api.rest.twitch;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.twitch.dto.TwitchLiveSettingsRequest;
import co.com.canalavuuna.api.rest.twitch.dto.TwitchStatusResponse;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.model.twitch.exceptions.InvalidTwitchLiveSettingsException;
import co.com.canalavuuna.usecase.twitch.ManageTwitchLiveSettingsUseCase;
import co.com.canalavuuna.usecase.twitch.ManageTwitchLiveUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** El canal de Twitch cuyos directos se anuncian en Discord, desde el panel. */
@RestController
@RequestMapping("/api/admin/twitch")
public class AdminTwitchController {

    private final ManageTwitchLiveUseCase twitch;
    private final ManageTwitchLiveSettingsUseCase settings;

    public AdminTwitchController(ManageTwitchLiveUseCase twitch, ManageTwitchLiveSettingsUseCase settings) {
        this.twitch = twitch;
        this.settings = settings;
    }

    @GetMapping
    public ResponseEntity<ResponseBuilder> status() {
        return ResponseBuilder.success(currentStatus(), MessagesEnum.TWITCH_STATUS_FETCHED);
    }

    /** {@code login}: el nombre del canal como aparece en twitch.tv/nombre. */
    @PutMapping("/{login}")
    public ResponseEntity<ResponseBuilder> connect(@PathVariable("login") String login) {
        twitch.connect(login);
        return ResponseBuilder.success(currentStatus(), MessagesEnum.TWITCH_CONNECTED);
    }

    /** Ajustes de los avisos (se conservan aunque se desconecte el canal). */
    @PatchMapping
    public ResponseEntity<ResponseBuilder> updateSettings(@RequestBody TwitchLiveSettingsRequest request) {
        if (request == null || request.announceDelaySeconds() == null) {
            throw new InvalidTwitchLiveSettingsException();
        }
        settings.update(request.announceDelaySeconds());
        return ResponseBuilder.success(currentStatus(), MessagesEnum.TWITCH_SETTINGS_SAVED);
    }

    @DeleteMapping
    public ResponseEntity<ResponseBuilder> disconnect() {
        twitch.disconnect();
        return ResponseBuilder.success(currentStatus(), MessagesEnum.TWITCH_DISCONNECTED);
    }

    private TwitchStatusResponse currentStatus() {
        return TwitchStatusResponse.from(twitch.status(), settings.settings());
    }
}

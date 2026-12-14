package co.com.canalavuuna.api.rest.twitch.dto;

import co.com.canalavuuna.model.twitch.TwitchLiveSettings;
import co.com.canalavuuna.model.twitch.TwitchStatus;
import co.com.canalavuuna.model.twitch.TwitchSubscription;

import java.time.Instant;

/**
 * Nunca lleva el secreto de la suscripcion.
 *
 * @param status estado de la suscripcion en Twitch: "enabled" (todo bien), "webhook_callback_verification_pending"
 *               (Twitch aun no verifico el callback) u otro (fallo: el back la vuelve a crear cada hora).
 * @param announceDelaySeconds cuanto se espera tras empezar un directo antes de anunciarlo (se ajusta en el panel).
 */
public record TwitchStatusResponse(boolean configured, boolean connected, String login, String displayName,
                                   String channelUrl, String status, boolean active, Instant lastAnnouncedAt,
                                   Instant connectedAt, Instant checkedAt,
                                   int announceDelaySeconds) {

    public static TwitchStatusResponse from(TwitchStatus status, TwitchLiveSettings settings) {
        TwitchSubscription s = status.subscription();
        if (s == null) {
            return new TwitchStatusResponse(status.configured(), false, null, null, null, null, false, null, null,
                    null, settings.announceDelaySeconds());
        }
        return new TwitchStatusResponse(status.configured(), true, s.login(), s.displayName(),
                "https://www.twitch.tv/" + s.login(), s.status(), s.isActive(), s.lastAnnouncedAt(), s.connectedAt(),
                s.checkedAt(), settings.announceDelaySeconds());
    }
}

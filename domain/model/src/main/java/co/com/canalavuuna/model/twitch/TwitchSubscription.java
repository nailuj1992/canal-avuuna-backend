package co.com.canalavuuna.model.twitch;

import java.time.Instant;

/**
 * El canal de Twitch cuyos directos se anuncian, y la suscripcion EventSub ({@code stream.online}) con la que Twitch
 * avisa al back. Hay como mucho una.
 *
 * @param subscriptionId id de la suscripcion en Twitch; null mientras se crea.
 * @param secret         firma (HMAC) de los avisos de Twitch. SECRETO: con el, cualquiera podria fingir un directo.
 * @param status         estado que da Twitch ("enabled", "webhook_callback_verification_pending", ...) o
 *                       {@link #MISSING} si Twitch ya no la tiene.
 * @param lastStreamId   ultimo directo anunciado: Twitch puede repetir un aviso.
 */
public record TwitchSubscription(String broadcasterId, String login, String displayName, String subscriptionId,
                                 String secret, String status, String lastStreamId, Instant lastAnnouncedAt,
                                 Instant connectedAt, Instant checkedAt) {

    public static final String ENABLED = "enabled";
    public static final String PENDING = "webhook_callback_verification_pending";
    public static final String MISSING = "missing";

    public TwitchSubscription withSubscription(String newSubscriptionId, String newStatus, Instant now) {
        return new TwitchSubscription(broadcasterId, login, displayName, newSubscriptionId, secret, newStatus,
                lastStreamId, lastAnnouncedAt, connectedAt, now);
    }

    public boolean isActive() {
        return ENABLED.equals(status) || PENDING.equals(status);
    }

    /** Sin el secreto: este record puede acabar en un log. */
    @Override
    public String toString() {
        return "TwitchSubscription[login=" + login + ", broadcasterId=" + broadcasterId + ", subscriptionId="
                + subscriptionId + ", status=" + status + ", secret=***]";
    }
}

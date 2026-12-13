package co.com.canalavuuna.model.twitch.gateways;

import co.com.canalavuuna.model.twitch.TwitchStream;
import co.com.canalavuuna.model.twitch.TwitchUser;

import java.util.Optional;

/**
 * La API de Twitch (Helix) con un token de aplicacion. Las llamadas que fallan lanzan
 * {@code TwitchRequestFailedException}, sin el secreto de la aplicacion.
 */
public interface TwitchClient {

    /** Hay aplicacion de Twitch configurada (client id y secret). */
    boolean isConfigured();

    Optional<TwitchUser> findUser(String login);

    /**
     * Pide a Twitch que avise (POST al callback del back, firmado con {@code secret}) cuando el canal empiece un
     * directo. Twitch primero verifica el callback. Devuelve el id de la suscripcion.
     */
    String subscribeToStreamOnline(String broadcasterId, String secret);

    /** Estado de la suscripcion en Twitch; vacio si ya no existe. */
    Optional<String> subscriptionStatus(String subscriptionId);

    /** Si ya no existe, no falla. */
    void unsubscribe(String subscriptionId);

    /** El directo en curso del canal; vacio si no esta en directo (o Twitch aun no lo lista). */
    Optional<TwitchStream> currentStream(String broadcasterId);
}

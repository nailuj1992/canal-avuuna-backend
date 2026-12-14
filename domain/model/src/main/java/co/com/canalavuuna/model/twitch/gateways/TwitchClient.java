package co.com.canalavuuna.model.twitch.gateways;

import co.com.canalavuuna.model.twitch.TwitchStream;
import co.com.canalavuuna.model.twitch.TwitchUser;
import co.com.canalavuuna.model.twitch.clip.TwitchClip;

import java.time.Instant;
import java.util.List;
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

    /**
     * Los clips del canal creados en [{@code from}, {@code to}), todas las paginas. Twitch los devuelve por vistas, no
     * por fecha: quien quiera todos debe pedirlos por intervalos.
     */
    List<TwitchClip> clips(String broadcasterId, Instant from, Instant to);
}

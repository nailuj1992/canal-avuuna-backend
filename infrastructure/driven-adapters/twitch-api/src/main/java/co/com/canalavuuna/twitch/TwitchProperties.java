package co.com.canalavuuna.twitch;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Aplicacion de Twitch ({@code app.twitch.*}) con la que el back se suscribe a los directos del canal. Sin client id o
 * secret no se anuncian directos.
 *
 * @param clientId     "Client ID" de la aplicacion (dev.twitch.tv -> Your Console -> Applications).
 * @param clientSecret secreto de la aplicacion. Solo en el back: nunca en el front, en logs ni en mensajes.
 * @param timeout      tiempo maximo por peticion.
 */
@ConfigurationProperties(prefix = "app.twitch")
public record TwitchProperties(String clientId, String clientSecret, Duration timeout) {

    public TwitchProperties {
        clientId = blankToNull(clientId);
        // Va en una cabecera: solo letras y digitos.
        if (clientId != null && !clientId.matches("[A-Za-z0-9]{1,64}")) {
            throw new IllegalArgumentException("TWITCH_CLIENT_ID must be the Client ID of the Twitch application");
        }
        clientSecret = blankToNull(clientSecret);
        timeout = timeout == null ? Duration.ofSeconds(10) : timeout;
    }

    public boolean configured() {
        return clientId != null && clientSecret != null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** Sin el secreto: este record puede acabar en un log de configuracion. */
    @Override
    public String toString() {
        return "TwitchProperties[clientId=" + clientId + ", clientSecret=" + (clientSecret == null ? "unset" : "***")
                + ", timeout=" + timeout + "]";
    }
}

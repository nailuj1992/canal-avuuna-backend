package co.com.canalavuuna.discord;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Aplicacion de Discord ({@code app.discord.*}) con la que el panel conecta el canal de anuncios. Sin client id o secret
 * no se puede conectar ningun canal.
 *
 * @param clientId     "Application ID" de la aplicacion (Discord Developer Portal -> OAuth2).
 * @param clientSecret secreto de la aplicacion. Solo en el back: nunca en el front, en logs ni en mensajes.
 * @param timeout      tiempo maximo por peticion.
 */
@ConfigurationProperties(prefix = "app.discord")
public record DiscordProperties(String clientId, String clientSecret, Duration timeout) {

    public DiscordProperties {
        clientId = blankToNull(clientId);
        if (clientId != null && !clientId.matches("\\d{1,20}")) {
            throw new IllegalArgumentException("DISCORD_CLIENT_ID must be the numeric Application ID");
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
        return "DiscordProperties[clientId=" + clientId + ", clientSecret=" + (clientSecret == null ? "unset" : "***")
                + ", timeout=" + timeout + "]";
    }
}

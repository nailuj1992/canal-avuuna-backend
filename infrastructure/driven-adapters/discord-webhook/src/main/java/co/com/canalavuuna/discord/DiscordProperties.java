package co.com.canalavuuna.discord;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.regex.Pattern;

/**
 * Discord ({@code app.discord.*}). Sin {@code chaptersWebhookUrl} no se anuncia nada.
 *
 * @param chaptersWebhookUrl webhook del canal donde se anuncian los capitulos (Discord: Ajustes del canal ->
 *                           Integraciones -> Webhooks). SECRETA: quien la tenga puede escribir en el canal. Nunca en el
 *                           front, en logs ni en mensajes de error.
 * @param chaptersRoleId     opcional: id numerico de un rol a mencionar en cada anuncio (p. ej. "Lectores").
 * @param timeout            tiempo maximo por peticion.
 */
@ConfigurationProperties(prefix = "app.discord")
public record DiscordProperties(String chaptersWebhookUrl, String chaptersRoleId, Duration timeout) {

    /** Solo webhooks de Discord: la URL sale de la configuracion, pero un error ahi no debe mandar datos a otro host. */
    static final Pattern WEBHOOK = Pattern.compile("^https://(?:ptb\\.|canary\\.)?discord(?:app)?\\.com/api/webhooks/"
            + "\\d+/[\\w-]+$");
    private static final Pattern SNOWFLAKE = Pattern.compile("^\\d{1,20}$");

    public DiscordProperties {
        chaptersWebhookUrl = blankToNull(chaptersWebhookUrl);
        if (chaptersWebhookUrl != null && !WEBHOOK.matcher(chaptersWebhookUrl).matches()) {
            // Sin la URL en el mensaje: es secreta.
            throw new IllegalArgumentException("DISCORD_CHAPTERS_WEBHOOK_URL must be a Discord webhook URL "
                    + "(https://discord.com/api/webhooks/<id>/<token>)");
        }
        chaptersRoleId = blankToNull(chaptersRoleId);
        if (chaptersRoleId != null && !SNOWFLAKE.matcher(chaptersRoleId).matches()) {
            throw new IllegalArgumentException("DISCORD_CHAPTERS_ROLE_ID must be the numeric id of a Discord role");
        }
        timeout = timeout == null ? Duration.ofSeconds(10) : timeout;
    }

    public boolean configured() {
        return chaptersWebhookUrl != null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** Sin la URL del webhook: este record puede acabar en un log de configuracion. */
    @Override
    public String toString() {
        return "DiscordProperties[chaptersWebhookUrl=" + (chaptersWebhookUrl == null ? "unset" : "***")
                + ", chaptersRoleId=" + chaptersRoleId + ", timeout=" + timeout + "]";
    }
}

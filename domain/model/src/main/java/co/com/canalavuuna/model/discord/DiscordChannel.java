package co.com.canalavuuna.model.discord;

import co.com.canalavuuna.model.discord.exceptions.InvalidDiscordRoleException;

import java.time.Instant;
import java.util.regex.Pattern;

/**
 * El canal de Discord donde se anuncian los capitulos: un webhook que Discord crea cuando el administrador elige el
 * servidor y el canal (OAuth2, scope {@code webhook.incoming}). Hay como mucho uno.
 *
 * @param webhookToken secreto: quien lo tenga puede escribir en el canal. Nunca sale del back ni aparece en logs.
 * @param roleId       opcional: rol a mencionar en cada anuncio.
 * @param lastError    por que fallo el ultimo anuncio (null si el ultimo salio bien), para mostrarlo en el panel.
 */
public record DiscordChannel(String webhookId, String webhookToken, String guildId, String channelId,
                             String webhookName, String roleId, Instant connectedAt, String lastError,
                             Instant lastErrorAt) {

    /** Ids de Discord ("snowflakes"): solo digitos. */
    private static final Pattern SNOWFLAKE = Pattern.compile("^\\d{1,20}$");
    private static final Pattern TOKEN = Pattern.compile("^[\\w-]{1,200}$");
    private static final int MAX_ERROR = 300;
    private static final int MAX_NAME = 100;

    public DiscordChannel {
        // Van en la URL del webhook: que nunca puedan cambiar su ruta.
        if (!isSnowflake(webhookId) || webhookToken == null || !TOKEN.matcher(webhookToken).matches()
                || !isSnowflake(guildId) || !isSnowflake(channelId)) {
            throw new IllegalArgumentException("Invalid Discord webhook data");
        }
        if (webhookName != null && webhookName.length() > MAX_NAME) {
            webhookName = webhookName.substring(0, MAX_NAME);
        }
        roleId = roleId == null || roleId.isBlank() ? null : roleId.strip();
        if (roleId != null && !isSnowflake(roleId)) {
            throw new InvalidDiscordRoleException();
        }
        if (lastError != null && lastError.length() > MAX_ERROR) {
            lastError = lastError.substring(0, MAX_ERROR);
        }
    }

    public static DiscordChannel connected(String webhookId, String webhookToken, String guildId, String channelId,
                                           String webhookName, Instant now) {
        return new DiscordChannel(webhookId, webhookToken, guildId, channelId, webhookName, null, now, null, null);
    }

    public DiscordChannel withRole(String newRoleId) {
        return new DiscordChannel(webhookId, webhookToken, guildId, channelId, webhookName, newRoleId, connectedAt,
                lastError, lastErrorAt);
    }

    public DiscordChannel withError(String error, Instant at) {
        return new DiscordChannel(webhookId, webhookToken, guildId, channelId, webhookName, roleId, connectedAt, error,
                at);
    }

    public DiscordChannel withoutError() {
        return lastError == null ? this : new DiscordChannel(webhookId, webhookToken, guildId, channelId, webhookName,
                roleId, connectedAt, null, null);
    }

    /** Abre el canal en Discord (web o app). */
    public String channelUrl() {
        return "https://discord.com/channels/" + guildId + "/" + channelId;
    }

    private static boolean isSnowflake(String value) {
        return value != null && SNOWFLAKE.matcher(value).matches();
    }

    /** Sin el token: este record puede acabar en un log. */
    @Override
    public String toString() {
        return "DiscordChannel[webhookId=" + webhookId + ", webhookToken=***, guildId=" + guildId + ", channelId="
                + channelId + ", webhookName=" + webhookName + ", roleId=" + roleId + ", connectedAt=" + connectedAt
                + ", lastError=" + lastError + ", lastErrorAt=" + lastErrorAt + "]";
    }
}

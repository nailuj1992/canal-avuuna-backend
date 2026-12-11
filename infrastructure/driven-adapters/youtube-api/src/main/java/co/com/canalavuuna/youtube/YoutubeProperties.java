package co.com.canalavuuna.youtube;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuracion de la API de YouTube ({@code app.youtube.*}). Sin {@code apiKey} o {@code channelId} la
 * sincronizacion queda desactivada y el catalogo se sirve tal como este.
 *
 * @param apiKey       clave de la YouTube Data API v3 (Google Cloud). Secreta: nunca en logs ni en mensajes.
 * @param channelId    id del canal principal ("UC...").
 * @param apiBaseUrl   base de la API (se cambia en pruebas).
 * @param webBaseUrl   base de youtube.com, para comprobar Shorts (se cambia en pruebas).
 * @param timeout      tiempo maximo por peticion.
 */
@ConfigurationProperties(prefix = "app.youtube")
public record YoutubeProperties(String apiKey, String channelId, String apiBaseUrl, String webBaseUrl,
                                Duration timeout) {

    public YoutubeProperties {
        apiKey = blankToNull(apiKey);
        channelId = blankToNull(channelId);
        apiBaseUrl = apiBaseUrl == null || apiBaseUrl.isBlank() ? "https://www.googleapis.com/youtube/v3" : apiBaseUrl;
        webBaseUrl = webBaseUrl == null || webBaseUrl.isBlank() ? "https://www.youtube.com" : webBaseUrl;
        timeout = timeout == null ? Duration.ofSeconds(10) : timeout;
    }

    public boolean configured() {
        return apiKey != null && channelId != null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** Sin la clave: este record puede acabar en un log de configuracion. */
    @Override
    public String toString() {
        return "YoutubeProperties[channelId=" + channelId + ", apiKey=" + (apiKey == null ? "unset" : "***") + "]";
    }
}

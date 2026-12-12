package co.com.canalavuuna.discord;

import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.discord.gateways.DiscordClient;
import co.com.canalavuuna.model.story.ChapterRelease;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/**
 * Cliente de la API de Discord.
 * <ul>
 *   <li>Conectar: OAuth2 con el scope {@code webhook.incoming}. Discord le pide al administrador servidor y canal, crea
 *       un webhook en ese canal y lo entrega al canjear el {@code code}. No hace falta bot.</li>
 *   <li>Anunciar: un mensaje al webhook con el enlace {@code /share/...} del front (el mismo del boton "Compartir"):
 *       Discord lo despliega con el titulo, el extracto y la imagen de las etiquetas Open Graph de
 *       {@code ShareController}.</li>
 * </ul>
 * El token del webhook y el secreto de la aplicacion nunca aparecen en excepciones ni en logs.
 */
@Component
public class DiscordApiClient implements DiscordClient {

    static final String SITE_NAME = "Avuuna & Náiluj";
    private static final String DISCORD_WEB = "https://discord.com";
    private static final String DISCORD_API = "https://discord.com/api/v10";
    private static final int MAX_ERROR_BODY = 200;

    private final DiscordProperties properties;
    private final String redirectUri;
    private final String frontendBase;
    private final String webBase;
    private final String apiBase;
    private final HttpClient http;
    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    public DiscordApiClient(DiscordProperties properties,
                            @Value("${app.public-url:http://localhost:8080}") String publicUrl,
                            @Value("${app.frontend-url:http://localhost:9000}") String frontendUrl) {
        this(properties, publicUrl, frontendUrl, DISCORD_WEB, DISCORD_API);
    }

    /** Para las pruebas: Discord simulado en un servidor local. */
    DiscordApiClient(DiscordProperties properties, String publicUrl, String frontendUrl, String webBase,
                     String apiBase) {
        this.properties = properties;
        this.redirectUri = withoutSlash(publicUrl) + "/api/admin/discord/callback";
        this.frontendBase = withoutSlash(frontendUrl);
        this.webBase = webBase;
        this.apiBase = apiBase;
        this.http = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    }

    @Override
    public boolean isConfigured() {
        return properties.configured();
    }

    @Override
    public String authorizationUrl(String state) {
        return webBase + "/oauth2/authorize?response_type=code&scope=webhook.incoming"
                + "&client_id=" + properties.clientId()
                + "&redirect_uri=" + encode(redirectUri)
                + "&state=" + encode(state);
    }

    @Override
    public DiscordChannel connect(String code, Instant now) {
        String form = "grant_type=authorization_code&code=" + encode(code) + "&redirect_uri=" + encode(redirectUri);
        String basic = Base64.getEncoder().encodeToString((properties.clientId() + ":" + properties.clientSecret())
                .getBytes(StandardCharsets.UTF_8));
        HttpResponse<String> response = send(HttpRequest.newBuilder(URI.create(apiBase + "/oauth2/token"))
                .timeout(properties.timeout())
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), "token exchange");
        if (response.statusCode() / 100 != 2) {
            throw new DiscordRequestFailedException("Discord token exchange " + describe(response), null);
        }
        try {
            JsonNode webhook = json.readTree(response.body()).path("webhook");
            return DiscordChannel.connected(webhook.path("id").asString(null), webhook.path("token").asString(null),
                    webhook.path("guild_id").asString(null), webhook.path("channel_id").asString(null),
                    webhook.path("name").asString(null), now);
        } catch (JacksonException | IllegalArgumentException e) {
            throw new DiscordRequestFailedException("Discord did not return a usable webhook", null);
        }
    }

    @Override
    public void announce(DiscordChannel channel, ChapterRelease release) {
        execute(channel, announcement(release, channel.roleId()));
    }

    @Override
    public void sendTest(DiscordChannel channel) {
        ObjectNode body = json.createObjectNode();
        body.put("content", "✅ Este canal quedó conectado a **" + SITE_NAME
                + "**: aquí se anunciarán los capítulos nuevos.");
        body.putObject("allowed_mentions").putArray("parse");
        execute(channel, body.toString());
    }

    @Override
    public void deleteWebhook(DiscordChannel channel) {
        HttpResponse<String> response = send(HttpRequest.newBuilder(webhookUri(channel, ""))
                .timeout(properties.timeout()).DELETE().build(), "delete webhook");
        if (response.statusCode() / 100 != 2 && response.statusCode() != 404) {
            throw new DiscordRequestFailedException("Discord webhook delete " + describe(response), null);
        }
    }

    String announcement(ChapterRelease release, String roleId) {
        String url = frontendBase + "/share/" + release.storySlug() + "/" + release.bookSlug() + "/"
                + release.chapterSlug();
        String text = (roleId != null ? "<@&" + roleId + "> " : "")
                + "📖 Nuevo capítulo de **" + escape(release.storyTitle()) + "** · "
                + escape(release.bookTitle()) + "\n"
                + "## " + escape(release.chapterTitle()) + "\n"
                + url;
        ObjectNode body = json.createObjectNode();
        body.put("content", text);
        // Los titulos son texto libre: que un "@everyone" en un titulo no notifique a todo el servidor. Solo el rol
        // configurado (si hay) puede mencionarse.
        ObjectNode mentions = body.putObject("allowed_mentions");
        mentions.putArray("parse");
        if (roleId != null) {
            mentions.putArray("roles").add(roleId);
        }
        return body.toString();
    }

    private void execute(DiscordChannel channel, String body) {
        // wait=true: Discord responde 200 cuando el mensaje ya esta en el canal (sin el, 204 antes de crearlo).
        HttpResponse<String> response = send(HttpRequest.newBuilder(webhookUri(channel, "?wait=true"))
                .timeout(properties.timeout())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), "webhook");
        if (response.statusCode() == 404) {
            throw new DiscordRequestFailedException("The webhook no longer exists in Discord (deleted?): "
                    + "connect the channel again", null);
        }
        if (response.statusCode() / 100 != 2) {
            throw new DiscordRequestFailedException("Discord webhook " + describe(response), null);
        }
    }

    /** El id y el token ya se validaron en {@link DiscordChannel}: no pueden cambiar la ruta. */
    private URI webhookUri(DiscordChannel channel, String query) {
        return URI.create(apiBase + "/webhooks/" + channel.webhookId() + "/" + channel.webhookToken() + query);
    }

    /** Escapa el markdown de Discord para que un titulo con "*" o "_" se vea tal cual. */
    static String escape(String text) {
        return text.replaceAll("([\\\\*_~`|>\\[\\]()#-])", "\\\\$1").replace("\n", " ");
    }

    private HttpResponse<String> send(HttpRequest request, String operation) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new DiscordRequestFailedException("Discord " + operation + " failed: "
                    + e.getClass().getSimpleName(), null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DiscordRequestFailedException("Discord " + operation + " interrupted", null);
        }
    }

    private static String describe(HttpResponse<String> response) {
        String body = response.body() == null ? "" : response.body().replaceAll("\\s+", " ");
        return "HTTP " + response.statusCode() + ": "
                + (body.length() > MAX_ERROR_BODY ? body.substring(0, MAX_ERROR_BODY) : body);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String withoutSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}

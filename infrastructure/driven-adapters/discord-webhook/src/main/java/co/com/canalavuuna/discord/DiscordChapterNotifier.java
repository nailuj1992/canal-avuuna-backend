package co.com.canalavuuna.discord;

import co.com.canalavuuna.model.story.ChapterRelease;
import co.com.canalavuuna.model.story.exceptions.AnnouncementFailedException;
import co.com.canalavuuna.model.story.gateways.ChapterReleaseNotifier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Anuncia un capitulo en un canal de Discord por webhook. El mensaje lleva el enlace {@code /share/...} del front (el
 * mismo que comparte el boton "Compartir"): Discord lo despliega con el titulo, el extracto y la imagen de las
 * etiquetas Open Graph que genera {@code ShareController}.
 *
 * <p>La URL del webhook es secreta: nunca aparece en excepciones ni en logs.
 */
@Component
public class DiscordChapterNotifier implements ChapterReleaseNotifier {

    private static final int MAX_ERROR_BODY = 300;

    private final URI webhook;
    private final String roleId;
    private final String frontendBase;
    private final Duration timeout;
    private final HttpClient http;
    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    public DiscordChapterNotifier(DiscordProperties properties,
                                  @Value("${app.frontend-url:http://localhost:9000}") String frontendUrl) {
        this(properties.configured() ? URI.create(properties.chaptersWebhookUrl()) : null, properties.chaptersRoleId(),
                frontendUrl, properties.timeout());
    }

    /** Para las pruebas: cualquier URL (un servidor local). */
    DiscordChapterNotifier(URI webhook, String roleId, String frontendUrl, Duration timeout) {
        this.webhook = webhook;
        this.roleId = roleId;
        this.frontendBase = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1)
                : frontendUrl;
        this.timeout = timeout;
        this.http = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    @Override
    public boolean isConfigured() {
        return webhook != null;
    }

    @Override
    public void announce(ChapterRelease release) {
        if (webhook == null) {
            throw new AnnouncementFailedException("Discord webhook not configured", null);
        }
        // wait=true: Discord responde 200 cuando el mensaje ya esta en el canal (sin el, 204 antes de crearlo).
        HttpRequest request = HttpRequest.newBuilder(URI.create(webhook + "?wait=true")).timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body(release))).build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new AnnouncementFailedException("Discord webhook failed: " + e.getClass().getSimpleName(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AnnouncementFailedException("Discord webhook interrupted", e);
        }
        if (response.statusCode() / 100 != 2) {
            throw new AnnouncementFailedException("Discord webhook " + describe(response), null);
        }
    }

    String body(ChapterRelease release) {
        String url = frontendBase + "/share/" + release.storySlug() + "/" + release.bookSlug() + "/"
                + release.chapterSlug();
        String text = (roleId != null ? "<@&" + roleId + "> " : "")
                + "\uD83D\uDCD6 Nuevo capítulo de **" + escape(release.storyTitle()) + "** · "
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

    /** Escapa el markdown de Discord para que un titulo con "*" o "_" se vea tal cual. */
    static String escape(String text) {
        return text.replaceAll("([\\\\*_~`|>\\[\\]()#-])", "\\\\$1").replace("\n", " ");
    }

    private static String describe(HttpResponse<String> response) {
        String body = response.body() == null ? "" : response.body();
        return "HTTP " + response.statusCode() + ": "
                + (body.length() > MAX_ERROR_BODY ? body.substring(0, MAX_ERROR_BODY) : body);
    }
}

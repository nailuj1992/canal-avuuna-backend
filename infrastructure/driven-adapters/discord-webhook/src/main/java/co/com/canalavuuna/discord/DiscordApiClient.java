package co.com.canalavuuna.discord;

import co.com.canalavuuna.model.discord.DiscordCard;
import co.com.canalavuuna.model.discord.DiscordChannel;
import co.com.canalavuuna.model.discord.DiscordMessage;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.discord.gateways.DiscordClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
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
 *   <li>Anunciar: un mensaje al webhook. El texto ya viene armado (plantilla del panel); aqui solo se decide a quien
 *       puede notificar ({@code allowed_mentions}): unicamente a la mencion elegida en el panel, nunca a una que
 *       aparezca en un titulo. Si el anuncio trae tarjeta (directos), va como embed con un boton de enlace; si Discord
 *       rechaza el boton, se reenvia sin el.</li>
 * </ul>
 * El token del webhook y el secreto de la aplicacion nunca aparecen en excepciones ni en logs.
 */
@Component
public class DiscordApiClient implements DiscordClient {

    private static final String DISCORD_WEB = "https://discord.com";
    private static final String DISCORD_API = "https://discord.com/api/v10";
    private static final int MAX_ERROR_BODY = 200;

    private final DiscordProperties properties;
    private final String redirectUri;
    private final String webBase;
    private final String apiBase;
    private final HttpClient http;
    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    public DiscordApiClient(DiscordProperties properties,
                            @Value("${app.public-url:http://localhost:8080}") String publicUrl) {
        this(properties, publicUrl, DISCORD_WEB, DISCORD_API);
    }

    /** Para las pruebas: Discord simulado en un servidor local. */
    DiscordApiClient(DiscordProperties properties, String publicUrl, String webBase, String apiBase) {
        this.properties = properties;
        this.redirectUri = withoutSlash(publicUrl) + "/api/admin/discord/callback";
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
    public DiscordChannel connect(String code, DiscordPurpose purpose, Instant now) {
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
            return DiscordChannel.connected(purpose, webhook.path("id").asString(null), webhook.path("token").asString(null),
                    webhook.path("guild_id").asString(null), webhook.path("channel_id").asString(null),
                    webhook.path("name").asString(null), now);
        } catch (JacksonException | IllegalArgumentException e) {
            throw new DiscordRequestFailedException("Discord did not return a usable webhook", null);
        }
    }

    @Override
    public void send(DiscordChannel channel, DiscordMessage message, boolean notify) {
        DiscordCard card = message.card();
        if (card == null || card.buttonLabel() == null) {
            execute(channel, body(message, notify, false), "?wait=true");
            return;
        }
        // with_components: Discord acepta botones de enlace en webhooks. Si aun asi rechaza el boton (400), el
        // anuncio sale igual, sin el: la tarjeta ya enlaza al canal.
        HttpResponse<String> response = post(channel, body(message, notify, true), "?wait=true&with_components=true");
        if (response.statusCode() == 400) {
            execute(channel, body(message, notify, false), "?wait=true");
            return;
        }
        check(response);
    }

    @Override
    public void deleteWebhook(DiscordChannel channel) {
        HttpResponse<String> response = send(HttpRequest.newBuilder(webhookUri(channel, ""))
                .timeout(properties.timeout()).DELETE().build(), "delete webhook");
        if (response.statusCode() / 100 != 2 && response.statusCode() != 404) {
            throw new DiscordRequestFailedException("Discord webhook delete " + describe(response), null);
        }
    }

    String body(DiscordMessage message, boolean notify) {
        return body(message, notify, true);
    }

    String body(DiscordMessage message, boolean notify, boolean withButton) {
        ObjectNode body = json.createObjectNode();
        body.put("content", message.content());
        DiscordCard card = message.card();
        if (card != null) {
            embed(body.putArray("embeds").addObject(), card);
            if (withButton && card.buttonLabel() != null && isHttps(card.url())) {
                ObjectNode button = body.putArray("components").addObject().put("type", 1)
                        .putArray("components").addObject();
                // type 2 = boton, style 5 = enlace (abre la URL; no llama al back).
                button.put("type", 2).put("style", 5).put("label", card.buttonLabel()).put("url", card.url());
            }
        }
        // El texto puede traer menciones escritas a mano o en un titulo: ninguna notifica. Solo la elegida en el panel,
        // y solo si notify (un mensaje de prueba no molesta a nadie).
        ObjectNode mentions = body.putObject("allowed_mentions");
        ArrayNode parse = mentions.putArray("parse");
        if (notify) {
            switch (message.mention()) {
                case EVERYONE, HERE -> parse.add("everyone");
                case ROLE -> mentions.putArray("roles").add(message.roleId());
                case NONE -> {
                    // Nadie.
                }
            }
        }
        return body.toString();
    }

    /** Los valores van como texto plano (en un embed Discord no interpreta menciones); las URLs, solo https. */
    private static void embed(ObjectNode embed, DiscordCard card) {
        if (card.authorName() != null) {
            ObjectNode author = embed.putObject("author").put("name", card.authorName());
            if (isHttps(card.url())) {
                author.put("url", card.url());
            }
            if (isHttps(card.authorIconUrl())) {
                author.put("icon_url", card.authorIconUrl());
            }
        }
        if (card.title() != null) {
            embed.put("title", card.title());
        }
        if (isHttps(card.url())) {
            embed.put("url", card.url());
        }
        embed.put("color", card.color());
        if (!card.fields().isEmpty()) {
            ArrayNode fields = embed.putArray("fields");
            card.fields().forEach(f -> fields.addObject().put("name", f.name()).put("value", f.value())
                    .put("inline", f.inline()));
        }
        if (isHttps(card.imageUrl())) {
            embed.putObject("image").put("url", card.imageUrl());
        }
        if (card.footer() != null) {
            embed.putObject("footer").put("text", card.footer());
        }
        if (card.timestamp() != null) {
            embed.put("timestamp", card.timestamp().toString());
        }
    }

    private static boolean isHttps(String url) {
        return url != null && url.startsWith("https://") && url.length() <= 2000;
    }

    /** wait=true: Discord responde 200 cuando el mensaje ya esta en el canal (sin el, 204 antes de crearlo). */
    private void execute(DiscordChannel channel, String body, String query) {
        check(post(channel, body, query));
    }

    private HttpResponse<String> post(DiscordChannel channel, String body, String query) {
        return send(HttpRequest.newBuilder(webhookUri(channel, query))
                .timeout(properties.timeout())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), "webhook");
    }

    private void check(HttpResponse<String> response) {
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

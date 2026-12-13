package co.com.canalavuuna.twitch;

import co.com.canalavuuna.model.twitch.TwitchStream;
import co.com.canalavuuna.model.twitch.TwitchUser;
import co.com.canalavuuna.model.twitch.exceptions.TwitchRequestFailedException;
import co.com.canalavuuna.model.twitch.gateways.TwitchClient;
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
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Cliente de la API de Twitch (Helix) con un token de aplicacion (client credentials): no hace falta que el streamer
 * autorice nada, porque {@code stream.online} y los datos de canales y directos son publicos.
 *
 * <p>Los avisos llegan por EventSub (webhook) a {@code <PUBLIC_URL>/api/public/twitch/eventsub}: Twitch exige HTTPS en
 * el puerto 443. El secreto de la aplicacion y el token nunca aparecen en excepciones ni en logs.
 */
@Component
public class TwitchHelixClient implements TwitchClient {

    static final String CALLBACK_PATH = "/api/public/twitch/eventsub";
    private static final String AUTH_BASE = "https://id.twitch.tv";
    private static final String API_BASE = "https://api.twitch.tv/helix";
    private static final int MAX_ERROR_BODY = 200;
    /** Se renueva un poco antes de que caduque. */
    private static final long EXPIRY_MARGIN_SECONDS = 300;

    private final TwitchProperties properties;
    private final String callback;
    private final String authBase;
    private final String apiBase;
    private final HttpClient http;
    private final JsonMapper json = JsonMapper.builder().build();
    private final AtomicReference<AppToken> token = new AtomicReference<>();

    @Autowired
    public TwitchHelixClient(TwitchProperties properties,
                             @Value("${app.public-url:http://localhost:8080}") String publicUrl) {
        this(properties, publicUrl, AUTH_BASE, API_BASE);
    }

    /** Para las pruebas: Twitch simulado en un servidor local. */
    TwitchHelixClient(TwitchProperties properties, String publicUrl, String authBase, String apiBase) {
        this.properties = properties;
        this.callback = (publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl)
                + CALLBACK_PATH;
        this.authBase = authBase;
        this.apiBase = apiBase;
        this.http = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    }

    @Override
    public boolean isConfigured() {
        return properties.configured();
    }

    @Override
    public Optional<TwitchUser> findUser(String login) {
        JsonNode user = helix("GET", "/users?login=" + encode(login), null, "users").path("data").path(0);
        if (user.isMissingNode() || user.path("id").asString("").isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new TwitchUser(user.path("id").asString(), user.path("login").asString(login),
                user.path("display_name").asString(null)));
    }

    @Override
    public String subscribeToStreamOnline(String broadcasterId, String secret) {
        ObjectNode body = json.createObjectNode();
        body.put("type", "stream.online");
        body.put("version", "1");
        body.putObject("condition").put("broadcaster_user_id", broadcasterId);
        ObjectNode transport = body.putObject("transport");
        transport.put("method", "webhook");
        transport.put("callback", callback);
        transport.put("secret", secret);
        HttpResponse<String> response = call("POST", "/eventsub/subscriptions", body.toString(), "subscribe");
        if (response.statusCode() == 409) {
            // Ya habia una (p. ej. de una conexion anterior cuya baja fallo): se borra y se crea con el secreto nuevo.
            deleteExisting(broadcasterId);
            response = call("POST", "/eventsub/subscriptions", body.toString(), "subscribe");
        }
        String id = parse(require(response, "subscribe"), "subscribe").path("data").path(0).path("id").asString("");
        if (id.isBlank()) {
            throw new TwitchRequestFailedException("Twitch subscribe: no subscription id in the response");
        }
        return id;
    }

    private void deleteExisting(String broadcasterId) {
        JsonNode data = helix("GET", "/eventsub/subscriptions?type=stream.online", null, "list subscriptions")
                .path("data");
        for (JsonNode sub : data) {
            if (broadcasterId.equals(sub.path("condition").path("broadcaster_user_id").asString(""))
                    && callback.equals(sub.path("transport").path("callback").asString(""))) {
                unsubscribe(sub.path("id").asString());
            }
        }
    }

    @Override
    public Optional<String> subscriptionStatus(String subscriptionId) {
        JsonNode sub = helix("GET", "/eventsub/subscriptions?subscription_id=" + encode(subscriptionId), null,
                "subscription status").path("data").path(0);
        String status = sub.path("status").asString("");
        return status.isBlank() ? Optional.empty() : Optional.of(status);
    }

    @Override
    public void unsubscribe(String subscriptionId) {
        HttpResponse<String> response = call("DELETE", "/eventsub/subscriptions?id=" + encode(subscriptionId), null,
                "unsubscribe");
        if (response.statusCode() != 404) {
            require(response, "unsubscribe");
        }
    }

    @Override
    public Optional<TwitchStream> currentStream(String broadcasterId) {
        JsonNode stream = helix("GET", "/streams?user_id=" + encode(broadcasterId), null, "streams")
                .path("data").path(0);
        if (stream.path("id").asString("").isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new TwitchStream(stream.path("id").asString(), blankToNull(stream.path("title")),
                blankToNull(stream.path("game_name"))));
    }

    private JsonNode helix(String method, String path, String body, String operation) {
        return parse(require(call(method, path, body, operation), operation), operation);
    }

    /** Con el token de aplicacion; si Twitch lo rechaza (caduco o se revoco), pide otro y reintenta una vez. */
    private HttpResponse<String> call(String method, String path, String body, String operation) {
        HttpResponse<String> response = send(helixRequest(method, path, body, appToken(false)), operation);
        if (response.statusCode() == 401) {
            response = send(helixRequest(method, path, body, appToken(true)), operation);
        }
        return response;
    }

    private HttpRequest helixRequest(String method, String path, String body, String accessToken) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(apiBase + path))
                .timeout(properties.timeout())
                .header("Client-Id", properties.clientId())
                .header("Authorization", "Bearer " + accessToken);
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        return builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body)).build();
    }

    private String appToken(boolean refresh) {
        AppToken current = token.get();
        if (!refresh && current != null && Instant.now().isBefore(current.expiresAt())) {
            return current.value();
        }
        if (!properties.configured()) {
            throw new TwitchRequestFailedException("Twitch is not configured");
        }
        // En el cuerpo, no en la URL: el secreto no debe acabar en logs de acceso.
        String form = "client_id=" + encode(properties.clientId()) + "&client_secret="
                + encode(properties.clientSecret()) + "&grant_type=client_credentials";
        HttpResponse<String> response = send(HttpRequest.newBuilder(URI.create(authBase + "/oauth2/token"))
                .timeout(properties.timeout())
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), "token");
        JsonNode body = parse(require(response, "token"), "token");
        String value = body.path("access_token").asString("");
        if (value.isBlank()) {
            throw new TwitchRequestFailedException("Twitch token: no access token in the response");
        }
        long expiresIn = Math.max(0, body.path("expires_in").asLong(0) - EXPIRY_MARGIN_SECONDS);
        AppToken fresh = new AppToken(value, Instant.now().plusSeconds(expiresIn));
        token.set(fresh);
        return fresh.value();
    }

    private HttpResponse<String> require(HttpResponse<String> response, String operation) {
        if (response.statusCode() / 100 != 2) {
            String body = response.body() == null ? "" : response.body().replaceAll("\\s+", " ");
            throw new TwitchRequestFailedException("Twitch " + operation + " HTTP " + response.statusCode() + ": "
                    + (body.length() > MAX_ERROR_BODY ? body.substring(0, MAX_ERROR_BODY) : body));
        }
        return response;
    }

    private JsonNode parse(HttpResponse<String> response, String operation) {
        try {
            String body = response.body();
            return body == null || body.isBlank() ? json.createObjectNode() : json.readTree(body);
        } catch (JacksonException e) {
            throw new TwitchRequestFailedException("Twitch " + operation + ": unreadable response");
        }
    }

    private HttpResponse<String> send(HttpRequest request, String operation) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new TwitchRequestFailedException("Twitch " + operation + " failed: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TwitchRequestFailedException("Twitch " + operation + " interrupted");
        }
    }

    private static String blankToNull(JsonNode node) {
        String value = node.asString("");
        return value.isBlank() ? null : value;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** Sin toString con el valor: no debe acabar en un log. */
    private record AppToken(String value, Instant expiresAt) {
        @Override
        public String toString() {
            return "AppToken[***]";
        }
    }
}

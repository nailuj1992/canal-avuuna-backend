package co.com.canalavuuna.openai;

import co.com.canalavuuna.model.adaptation.AiCompletion;
import co.com.canalavuuna.model.adaptation.AiPrompt;
import co.com.canalavuuna.model.adaptation.exceptions.AiProviderException;
import co.com.canalavuuna.model.adaptation.gateways.AiProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;

/**
 * Proveedor OpenAI: API oficial de Chat Completions ({@code POST /v1/chat/completions}) con respuesta en JSON
 * ({@code response_format: json_object}). Devuelve el texto, el modelo que respondio y los tokens que informa la API
 * ({@code usage}). Errores: 429 (salvo cuota agotada), 5xx, 408 y tiempos agotados se pueden reintentar; 400/401/403,
 * cuota agotada o una respuesta cortada por el limite de salida, no. La clave va solo en la cabecera
 * {@code Authorization} y nunca aparece en excepciones ni logs; tampoco el texto enviado.
 */
@Component
public class OpenAiProvider implements AiProvider {

    private static final String API = "https://api.openai.com/v1";
    private static final int MAX_ERROR = 200;
    private static final String MESSAGE = "message";
    private static final String CONTENT = "content";

    private final OpenAiProperties properties;
    private final String apiBase;
    private final HttpClient http;
    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    public OpenAiProvider(OpenAiProperties properties) {
        this(properties, API);
    }

    /** Para las pruebas: OpenAI simulado en un servidor local. */
    OpenAiProvider(OpenAiProperties properties, String apiBase) {
        this.properties = properties;
        this.apiBase = apiBase;
        this.http = HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(10)).build();
    }

    @Override
    public String name() {
        return "openai";
    }

    @Override
    public String model() {
        return properties.model();
    }

    @Override
    public boolean isConfigured() {
        return properties.configured();
    }

    @Override
    public AiCompletion complete(AiPrompt prompt) {
        if (!properties.configured()) {
            throw new AiProviderException("OpenAI is not configured", false);
        }
        HttpResponse<String> response = send(HttpRequest.newBuilder(URI.create(apiBase + "/chat/completions"))
                .timeout(properties.timeout())
                .header("Authorization", "Bearer " + properties.apiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body(prompt))).build());
        int status = response.statusCode();
        if (status / 100 != 2) {
            throw failure(response);
        }
        try {
            JsonNode root = json.readTree(response.body());
            JsonNode choice = root.path("choices").path(0);
            if ("length".equals(choice.path("finish_reason").asString(""))) {
                throw new AiProviderException("OpenAI cut the answer at the output limit; lower "
                        + "app.adaptation.chunk-characters or raise app.adaptation.max-output-tokens", false);
            }
            String content = choice.path(MESSAGE).path(CONTENT).asString(null);
            if (content == null || content.isBlank()) {
                String refusal = choice.path(MESSAGE).path("refusal").asString("");
                throw new AiProviderException(refusal.isBlank() ? "OpenAI returned an empty answer"
                        : "OpenAI refused: " + truncate(refusal), true);
            }
            JsonNode usage = root.path("usage");
            return new AiCompletion(content, usage.path("prompt_tokens").asInt(0),
                    usage.path("completion_tokens").asInt(0), root.path("model").asString(properties.model()));
        } catch (JacksonException e) {
            throw new AiProviderException("OpenAI returned an unreadable answer", true);
        }
    }

    String body(AiPrompt prompt) {
        ObjectNode body = json.createObjectNode();
        body.put("model", properties.model());
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "system").put(CONTENT, prompt.system());
        messages.addObject().put("role", "user").put(CONTENT, prompt.user());
        body.putObject("response_format").put("type", "json_object");
        body.put("max_completion_tokens", prompt.maxOutputTokens());
        return json.writeValueAsString(body);
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            throw new AiProviderException("OpenAI did not answer in time", true);
        } catch (IOException e) {
            throw new AiProviderException("OpenAI could not be reached", true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiProviderException("interrupted", false);
        }
    }

    private AiProviderException failure(HttpResponse<String> response) {
        int status = response.statusCode();
        String code = "";
        String message = "";
        try {
            JsonNode error = json.readTree(response.body()).path("error");
            code = error.path("code").asString("");
            message = error.path(MESSAGE).asString("");
        } catch (JacksonException e) {
            // cuerpo no JSON: basta con el estado
        }
        boolean quota = "insufficient_quota".equals(code);
        boolean retryable = !quota && (status == 429 || status == 408 || status >= 500);
        String reason = switch (status) {
            case 401, 403 -> "OpenAI rejected the API key or the project has no access to the model";
            default -> "OpenAI answered " + status + (code.isBlank() ? "" : " (" + code + ")")
                    + (message.isBlank() ? "" : ": " + truncate(message));
        };
        return new AiProviderException(reason, retryable);
    }

    private static String truncate(String text) {
        return text.length() > MAX_ERROR ? text.substring(0, MAX_ERROR) : text;
    }
}

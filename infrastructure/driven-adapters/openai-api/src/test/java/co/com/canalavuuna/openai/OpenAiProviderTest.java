package co.com.canalavuuna.openai;

import co.com.canalavuuna.model.adaptation.AiCompletion;
import co.com.canalavuuna.model.adaptation.AiPrompt;
import co.com.canalavuuna.model.adaptation.exceptions.AiProviderException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** OpenAI simulado en un servidor HTTP local: nunca se llama a la API real. */
class OpenAiProviderTest {

    private static final String KEY = "sk-test-secret-123";
    private static final AiPrompt PROMPT = new AiPrompt("system rules", "{\"units\":[]}", 4000);

    private HttpServer server;
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String answer = "";
    private OpenAiProvider provider;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        provider = new OpenAiProvider(new OpenAiProperties(KEY, "gpt-4.1", Duration.ofSeconds(5)),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void reply(int code, String body) {
        status = code;
        answer = body;
    }

    @Test
    void sendsTheOfficialChatCompletionsRequestAndReadsModelAndTokens() {
        reply(200, """
                {"id":"x","model":"gpt-4.1-2025-04-14","choices":[{"index":0,"finish_reason":"stop",
                 "message":{"role":"assistant","content":"{\\"units\\":[]}"}}],
                 "usage":{"prompt_tokens":1234,"completion_tokens":567,"total_tokens":1801}}""");

        AiCompletion completion = provider.complete(PROMPT);

        assertThat(completion.text()).isEqualTo("{\"units\":[]}");
        assertThat(completion.model()).isEqualTo("gpt-4.1-2025-04-14");
        assertThat(completion.inputTokens()).isEqualTo(1234);
        assertThat(completion.outputTokens()).isEqualTo(567);
        assertThat(authorization.get()).isEqualTo("Bearer " + KEY);

        JsonNode sent = JsonMapper.builder().build().readTree(requestBody.get());
        assertThat(sent.path("model").asString()).isEqualTo("gpt-4.1");
        assertThat(sent.path("messages").get(0).path("role").asString()).isEqualTo("system");
        assertThat(sent.path("messages").get(0).path("content").asString()).isEqualTo("system rules");
        assertThat(sent.path("messages").get(1).path("role").asString()).isEqualTo("user");
        assertThat(sent.path("response_format").path("type").asString()).isEqualTo("json_object");
        assertThat(sent.path("max_completion_tokens").asInt()).isEqualTo(4000);
        assertThat(requestBody.get()).doesNotContain(KEY);
    }

    @Test
    void rateLimitsAndServerErrorsCanBeRetried() {
        reply(429, "{\"error\":{\"code\":\"rate_limit_exceeded\",\"message\":\"slow down\"}}");
        assertThatThrownBy(() -> provider.complete(PROMPT)).isInstanceOfSatisfying(AiProviderException.class,
                e -> assertThat(e.isRetryable()).isTrue());
        reply(503, "not json");
        assertThatThrownBy(() -> provider.complete(PROMPT)).isInstanceOfSatisfying(AiProviderException.class,
                e -> assertThat(e.isRetryable()).isTrue());
    }

    @Test
    void anExhaustedQuotaIsNotRetried() {
        reply(429, "{\"error\":{\"code\":\"insufficient_quota\",\"message\":\"You exceeded your quota\"}}");
        assertThatThrownBy(() -> provider.complete(PROMPT)).isInstanceOfSatisfying(AiProviderException.class,
                e -> {
                    assertThat(e.isRetryable()).isFalse();
                    assertThat(e.getMessage()).contains("insufficient_quota");
                });
    }

    @Test
    void aRejectedKeyIsReportedWithoutEchoingIt() {
        reply(401, "{\"error\":{\"code\":\"invalid_api_key\",\"message\":\"Incorrect API key provided: " + KEY
                + "\"}}");
        assertThatThrownBy(() -> provider.complete(PROMPT)).isInstanceOfSatisfying(AiProviderException.class,
                e -> {
                    assertThat(e.isRetryable()).isFalse();
                    assertThat(e.getMessage()).doesNotContain(KEY).doesNotContain("sk-");
                });
    }

    @Test
    void anAnswerCutByTheOutputLimitIsNotRetried() {
        reply(200, """
                {"model":"gpt-4.1","choices":[{"finish_reason":"length","message":{"content":"{\\"units\\":["}}],
                 "usage":{"prompt_tokens":10,"completion_tokens":4000}}""");
        assertThatThrownBy(() -> provider.complete(PROMPT)).isInstanceOfSatisfying(AiProviderException.class,
                e -> {
                    assertThat(e.isRetryable()).isFalse();
                    assertThat(e.getMessage()).contains("max-output-tokens");
                });
    }

    @Test
    void anEmptyAnswerOrRefusalCanBeRetried() {
        reply(200, "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":null,\"refusal\":\"no\"}}]}");
        assertThatThrownBy(() -> provider.complete(PROMPT)).isInstanceOfSatisfying(AiProviderException.class,
                e -> assertThat(e.isRetryable()).isTrue());
    }

    @Test
    void withoutKeyItIsNotConfiguredAndNeverCallsOut() {
        OpenAiProvider off = new OpenAiProvider(new OpenAiProperties(" ", null, null),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
        assertThat(off.isConfigured()).isFalse();
        assertThat(off.model()).isEqualTo("gpt-4.1");
        assertThatThrownBy(() -> off.complete(PROMPT)).isInstanceOf(AiProviderException.class);
        assertThat(requestBody.get()).isNull();
        assertThat(new OpenAiProperties(KEY, null, null).toString()).doesNotContain(KEY);
    }
}

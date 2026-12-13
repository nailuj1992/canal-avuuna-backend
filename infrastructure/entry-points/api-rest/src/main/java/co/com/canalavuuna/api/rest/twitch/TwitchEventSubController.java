package co.com.canalavuuna.api.rest.twitch;

import co.com.canalavuuna.usecase.twitch.ManageTwitchLiveUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Los avisos de Twitch (EventSub por webhook). Publico, pero cada aviso va firmado (HMAC-SHA256) con el secreto de la
 * suscripcion: sin la firma correcta, 403. Avisos de hace mas de 10 minutos se rechazan (repeticiones).
 *
 * <p>Twitch espera respuesta en pocos segundos: el anuncio se hace despues, en {@link TwitchStreamOnlineDispatcher}.
 */
@RestController
@RequestMapping(TwitchEventSubController.PATH)
public class TwitchEventSubController {

    public static final String PATH = "/api/public/twitch/eventsub";
    static final String MESSAGE_ID = "Twitch-Eventsub-Message-Id";
    static final String TIMESTAMP = "Twitch-Eventsub-Message-Timestamp";
    static final String SIGNATURE = "Twitch-Eventsub-Message-Signature";
    static final String TYPE = "Twitch-Eventsub-Message-Type";
    private static final Duration MAX_AGE = Duration.ofMinutes(10);
    private static final Logger log = LoggerFactory.getLogger(TwitchEventSubController.class);

    private final ManageTwitchLiveUseCase twitch;
    private final TwitchStreamOnlineDispatcher dispatcher;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();

    public TwitchEventSubController(ManageTwitchLiveUseCase twitch, TwitchStreamOnlineDispatcher dispatcher,
                                    Clock clock) {
        this.twitch = twitch;
        this.dispatcher = dispatcher;
        this.clock = clock;
    }

    @PostMapping
    public ResponseEntity<String> receive(@RequestHeader(value = MESSAGE_ID, required = false) String messageId,
                                          @RequestHeader(value = TIMESTAMP, required = false) String timestamp,
                                          @RequestHeader(value = SIGNATURE, required = false) String signature,
                                          @RequestHeader(value = TYPE, required = false) String type,
                                          @RequestBody(required = false) byte[] rawBody) {
        byte[] body = rawBody == null ? new byte[0] : rawBody;
        Optional<String> secret = twitch.callbackSecret();
        if (secret.isEmpty() || messageId == null || timestamp == null || signature == null || type == null
                || !fresh(timestamp) || !validSignature(secret.get(), messageId, timestamp, body, signature)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        JsonNode message;
        try {
            message = json.readTree(body);
        } catch (JacksonException e) {
            return ResponseEntity.badRequest().build();
        }
        String subscriptionId = message.path("subscription").path("id").asString("");
        switch (type) {
            case "webhook_callback_verification" -> {
                twitch.markVerified(subscriptionId);
                log.info("Twitch EventSub subscription verified");
                return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN)
                        .body(message.path("challenge").asString(""));
            }
            case "revocation" -> {
                String status = message.path("subscription").path("status").asString("");
                log.warn("Twitch EventSub subscription revoked: {}", status);
                twitch.markRevoked(subscriptionId, status);
            }
            case "notification" -> {
                JsonNode event = message.path("event");
                if ("stream.online".equals(message.path("subscription").path("type").asString(""))
                        && "live".equals(event.path("type").asString("live"))) {
                    dispatcher.dispatch(event.path("broadcaster_user_id").asString(""), event.path("id").asString(""),
                            event.path("broadcaster_user_login").asString(""),
                            event.path("broadcaster_user_name").asString(""));
                }
            }
            default -> {
                // Tipos nuevos: se aceptan sin hacer nada.
            }
        }
        return ResponseEntity.noContent().build();
    }

    private boolean fresh(String timestamp) {
        try {
            Instant sent = Instant.parse(timestamp);
            Instant now = clock.instant();
            return !sent.isBefore(now.minus(MAX_AGE)) && !sent.isAfter(now.plus(MAX_AGE));
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    static boolean validSignature(String secret, String messageId, String timestamp, byte[] body,
                                  String signature) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update(messageId.getBytes(StandardCharsets.UTF_8));
            mac.update(timestamp.getBytes(StandardCharsets.UTF_8));
            String expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    signature.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            return false;
        }
    }
}

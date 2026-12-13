package co.com.canalavuuna.api.rest.discord;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.auth.FrontendUrls;
import co.com.canalavuuna.api.rest.auth.SessionCookieProperties;
import co.com.canalavuuna.api.rest.discord.dto.DiscordStatusResponse;
import co.com.canalavuuna.api.rest.discord.dto.MessageTemplateRequest;
import co.com.canalavuuna.api.rest.discord.dto.MessageTemplateResponse;
import co.com.canalavuuna.model.discord.DiscordPurpose;
import co.com.canalavuuna.model.discord.MessageKind;
import co.com.canalavuuna.model.discord.exceptions.DiscordNotConfiguredException;
import co.com.canalavuuna.model.discord.exceptions.DiscordRequestFailedException;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.usecase.discord.ManageDiscordChannelUseCase;
import co.com.canalavuuna.usecase.discord.ManageMessageTemplatesUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;

/**
 * Canales de Discord de los anuncios (uno por tipo: capitulos, YouTube, directos) y sus mensajes, desde el panel.
 * <ol>
 *   <li>{@code GET /connect?purpose=}: navegacion de pagina completa desde el panel. Guarda un {@code state} aleatorio
 *       (con el tipo de canal) en una cookie HttpOnly y redirige a Discord, donde el administrador elige servidor y
 *       canal.</li>
 *   <li>{@code GET /callback}: Discord vuelve aqui (a traves del proxy del front, asi que llega la cookie de sesion).
 *       Si el {@code state} coincide con la cookie, se canjea el {@code code} y se guarda el webhook. Siempre termina
 *       redirigiendo al panel con {@code ?connected=<tipo>} o {@code ?error=<codigo fijo>}.</li>
 * </ol>
 * Todo esta bajo {@code /api/admin/**}: sin sesion de administrador, 401.
 */
@RestController
@RequestMapping("/api/admin/discord")
public class AdminDiscordController {

    private static final Logger log = LoggerFactory.getLogger(AdminDiscordController.class);
    static final String STATE_COOKIE = "ca_discord_state";
    static final String CALLBACK_PATH = "/api/admin/discord/callback";
    private static final Duration STATE_TTL = Duration.ofMinutes(10);
    private static final String PANEL = "/admin/discord";

    private final ManageDiscordChannelUseCase discord;
    private final ManageMessageTemplatesUseCase templates;
    private final FrontendUrls front;
    private final SessionCookieProperties cookies;
    private final SecureRandom random = new SecureRandom();

    public AdminDiscordController(ManageDiscordChannelUseCase discord, ManageMessageTemplatesUseCase templates,
                                  FrontendUrls front, SessionCookieProperties cookies) {
        this.discord = discord;
        this.templates = templates;
        this.front = front;
        this.cookies = cookies;
    }

    @GetMapping
    public ResponseEntity<ResponseBuilder> status() {
        return ResponseBuilder.success(DiscordStatusResponse.from(discord.status()),
                MessagesEnum.DISCORD_STATUS_FETCHED);
    }

    @GetMapping("/connect")
    public ResponseEntity<Void> connect(@RequestParam(value = "purpose", defaultValue = "CHAPTERS") String purpose) {
        DiscordPurpose target = purpose(purpose);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        // El tipo de canal viaja en el state (Discord lo devuelve tal cual) y en la cookie: se usa el de la cookie.
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) + "." + target.name();
        String authorizationUrl;
        try {
            authorizationUrl = discord.authorizationUrl(state);
        } catch (DiscordNotConfiguredException e) {
            return backToPanel("error=not_configured", null);
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(authorizationUrl))
                .header(HttpHeaders.SET_COOKIE, stateCookie(state, STATE_TTL).toString()).build();
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(@RequestParam(value = "code", required = false) String code,
                                         @RequestParam(value = "state", required = false) String state,
                                         @RequestParam(value = "error", required = false) String error,
                                         @CookieValue(value = STATE_COOKIE, required = false) String expectedState) {
        ResponseCookie clear = stateCookie("", Duration.ZERO);
        DiscordPurpose purpose = sameState(state, expectedState) ? purposeOf(expectedState) : null;
        if (purpose == null) {
            // Otro navegador, una pestaña vieja o alguien intentando que el panel conecte SU canal.
            return backToPanel("error=state", clear);
        }
        if (error != null || code == null || code.isBlank()) {
            return backToPanel("error=cancelled", clear);
        }
        try {
            discord.connect(code, purpose);
        } catch (DiscordRequestFailedException e) {
            log.warn("Discord connection failed: {}", e.getDetail());
            return backToPanel("error=failed", clear);
        } catch (DiscordNotConfiguredException e) {
            return backToPanel("error=not_configured", clear);
        }
        log.info("Discord channel connected for {} announcements", purpose);
        return backToPanel("connected=" + purpose.name(), clear);
    }

    /** Envia el mensaje de ese tipo, con datos de ejemplo, a su canal. La mencion se ve pero no notifica. */
    @PostMapping("/test/{kind}")
    public ResponseEntity<ResponseBuilder> test(@PathVariable("kind") String kind) {
        discord.sendTest(kind(kind));
        return ResponseBuilder.success(DiscordStatusResponse.from(discord.status()), MessagesEnum.DISCORD_TEST_SENT);
    }

    @DeleteMapping("/{purpose}")
    public ResponseEntity<ResponseBuilder> disconnect(@PathVariable("purpose") String purpose) {
        discord.disconnect(purpose(purpose));
        return ResponseBuilder.success(DiscordStatusResponse.from(discord.status()),
                MessagesEnum.DISCORD_DISCONNECTED);
    }

    @GetMapping("/messages")
    public ResponseEntity<ResponseBuilder> messages() {
        return ResponseBuilder.success(templates.list().stream().map(MessageTemplateResponse::from).toList(),
                MessagesEnum.DISCORD_TEMPLATES_FETCHED);
    }

    @PutMapping("/messages/{kind}")
    public ResponseEntity<ResponseBuilder> updateMessage(@PathVariable("kind") String kind,
                                                         @RequestBody MessageTemplateRequest request) {
        return ResponseBuilder.success(MessageTemplateResponse.from(templates.update(kind(kind), request.text(),
                request.mention(), request.roleId())), MessagesEnum.DISCORD_TEMPLATE_SAVED);
    }

    /** Vuelve al texto por defecto (la mencion se conserva). */
    @DeleteMapping("/messages/{kind}/text")
    public ResponseEntity<ResponseBuilder> resetMessage(@PathVariable("kind") String kind) {
        return ResponseBuilder.success(MessageTemplateResponse.from(templates.resetText(kind(kind))),
                MessagesEnum.DISCORD_TEMPLATE_RESET);
    }

    /** Un valor desconocido lanza IllegalArgumentException: 400. */
    private static DiscordPurpose purpose(String value) {
        return DiscordPurpose.valueOf(value.strip().toUpperCase(Locale.ROOT));
    }

    private static MessageKind kind(String value) {
        return MessageKind.valueOf(value.strip().toUpperCase(Locale.ROOT));
    }

    /** null si el state no trae un tipo valido. */
    static DiscordPurpose purposeOf(String state) {
        int dot = state.lastIndexOf('.');
        try {
            return dot < 0 ? null : DiscordPurpose.valueOf(state.substring(dot + 1));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private ResponseEntity<Void> backToPanel(String query, ResponseCookie cookie) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(front.base() + PANEL + "?" + query));
        if (cookie != null) {
            builder.header(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return builder.build();
    }

    /** Solo viaja al callback. Lax: llega en la redireccion de vuelta desde discord.com (navegacion GET). */
    private ResponseCookie stateCookie(String value, Duration maxAge) {
        return ResponseCookie.from(STATE_COOKIE, value).httpOnly(true).secure(cookies.secure()).sameSite("Lax")
                .path(CALLBACK_PATH).maxAge(maxAge).build();
    }

    static boolean sameState(String received, String expected) {
        if (received == null || expected == null || expected.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(received.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }
}

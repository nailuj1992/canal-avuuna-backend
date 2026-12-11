package co.com.canalavuuna.api.rest.auth;

import co.com.canalavuuna.model.admin.IssuedAccessToken;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;

/** Escribe y borra la cookie de sesion (HttpOnly: el JavaScript del front nunca ve el token). */
@Component
public class SessionCookies {

    private final SessionCookieProperties properties;
    private final Clock clock;

    public SessionCookies(SessionCookieProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void write(HttpServletResponse response, IssuedAccessToken token) {
        Duration maxAge = Duration.between(clock.instant(), token.expiresAt());
        response.addHeader(HttpHeaders.SET_COOKIE, base(token.token()).maxAge(maxAge).build().toString());
    }

    public void clear(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, base("").maxAge(Duration.ZERO).build().toString());
    }

    public String name() {
        return properties.name();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(properties.name(), value)
                .httpOnly(true)
                .secure(properties.secure())
                .sameSite(properties.sameSite())
                .path("/");
        if (properties.domain() != null) {
            builder.domain(properties.domain());
        }
        return builder;
    }
}

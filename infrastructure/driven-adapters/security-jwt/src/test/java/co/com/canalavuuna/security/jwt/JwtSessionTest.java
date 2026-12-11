package co.com.canalavuuna.security.jwt;

import co.com.canalavuuna.model.admin.IssuedAccessToken;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtSessionTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final String COOKIE = "ca_session";
    private static final long GITHUB_ID = 1001;

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final JwtProperties properties = properties("test-secret-0123456789abcdef0123456789");
    private final UUID adminId = UUID.randomUUID();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validCookieAuthenticatesAsAdmin() throws Exception {
        Authentication auth = filter(Set.of(GITHUB_ID), clock).apply(cookieRequest(issue(properties, clock)));

        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo(adminId.toString());
        assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_ADMIN");
    }

    @Test
    void bearerHeaderAlsoWorks() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + issue(properties, clock).token());

        assertThat(filter(Set.of(GITHUB_ID), clock).apply(request)).isNotNull();
    }

    @Test
    void accountRemovedFromAllowListIsNotAuthenticated() throws Exception {
        assertThat(filter(Set.of(), clock).apply(cookieRequest(issue(properties, clock)))).isNull();
    }

    @Test
    void expiredTokenIsNotAuthenticated() throws Exception {
        Clock later = Clock.offset(clock, Duration.ofHours(13));
        assertThat(filter(Set.of(GITHUB_ID), later).apply(cookieRequest(issue(properties, clock)))).isNull();
    }

    @Test
    void tokenSignedWithAnotherSecretIsNotAuthenticated() throws Exception {
        IssuedAccessToken forged = issue(properties("another-secret-0123456789abcdef012345"), clock);
        assertThat(filter(Set.of(GITHUB_ID), clock).apply(cookieRequest(forged))).isNull();
    }

    @Test
    void garbageIsNotAuthenticated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(COOKIE, "not-a-jwt"));
        assertThat(filter(Set.of(GITHUB_ID), clock).apply(request)).isNull();
    }

    private IssuedAccessToken issue(JwtProperties props, Clock at) {
        IssuedAccessToken token = new JwtAccessTokenIssuer(props, at).issue(adminId, GITHUB_ID);
        assertThat(token.expiresAt()).isEqualTo(at.instant().plus(Duration.ofHours(12)));
        return token;
    }

    private static MockHttpServletRequest cookieRequest(IssuedAccessToken token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(COOKIE, token.token()));
        return request;
    }

    private interface Run {
        Authentication apply(MockHttpServletRequest request) throws Exception;
    }

    private Run filter(Set<Long> allowed, Clock at) {
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(properties, allowed::contains, COOKIE, at);
        return request -> {
            SecurityContextHolder.clearContext();
            filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
            return SecurityContextHolder.getContext().getAuthentication();
        };
    }

    private static JwtProperties properties(String secret) {
        JwtProperties props = new JwtProperties();
        props.setSecret(secret);
        return props;
    }
}

package co.com.canalavuuna.security.jwt;

import co.com.canalavuuna.model.admin.gateways.AdminAllowList;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Date;
import java.util.List;

/**
 * Autentica la peticion con el token de sesion, leido de la cookie de sesion o, si no esta, de la cabecera
 * {@code Authorization: Bearer}. Solo acepta tokens de este servicio (HS256, firma valida, emisor esperado, sin
 * vencer, con sujeto) cuya cuenta de GitHub siga en la lista de permitidos. Cualquier otra cosa deja la peticion sin
 * autenticar: las rutas protegidas responden 401 desde la cadena de seguridad.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ADMIN_ROLE = "ADMIN";
    private static final String BEARER = "Bearer ";

    private final JwtProperties properties;
    private final AdminAllowList allowList;
    private final String cookieName;
    private final Clock clock;

    public JwtAuthenticationFilter(JwtProperties properties, AdminAllowList allowList, String cookieName,
                                   Clock clock) {
        this.properties = properties;
        this.allowList = allowList;
        this.cookieName = cookieName;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        String token = tokenOf(request);
        if (token != null) {
            authenticate(token);
        }
        filterChain.doFilter(request, response);
    }

    private String tokenOf(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (cookieName.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }
        String header = request.getHeader("Authorization");
        return header != null && header.startsWith(BEARER) ? header.substring(BEARER.length()) : null;
    }

    private void authenticate(String token) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())) {
                return;
            }
            boolean validSignature = jwt.verify(
                    new MACVerifier(properties.getSecret().getBytes(StandardCharsets.UTF_8)));
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Date expiration = claims.getExpirationTime();
            if (!validSignature || expiration == null || !expiration.toInstant().isAfter(clock.instant())
                    || !properties.getIssuer().equals(claims.getIssuer())) {
                return;
            }
            String adminId = claims.getSubject();
            Long githubId = claims.getLongClaim(JwtAccessTokenIssuer.GITHUB_ID_CLAIM);
            if (adminId == null || adminId.isBlank() || githubId == null || !allowList.allows(githubId)) {
                return;
            }
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    adminId, null, List.of(new SimpleGrantedAuthority("ROLE_" + ADMIN_ROLE)));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (Exception e) {
            SecurityContextHolder.clearContext();
        }
    }
}

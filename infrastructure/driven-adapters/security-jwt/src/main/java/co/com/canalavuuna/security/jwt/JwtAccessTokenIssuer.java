package co.com.canalavuuna.security.jwt;

import co.com.canalavuuna.model.admin.IssuedAccessToken;
import co.com.canalavuuna.model.admin.gateways.AccessTokenIssuer;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Emite el token de sesion del administrador, firmado HS256. Claims: {@code sub} = id del administrador,
 * {@code gh} = id de GitHub (para revalidar la lista de permitidos en cada peticion).
 */
@Component
public class JwtAccessTokenIssuer implements AccessTokenIssuer {

    static final String GITHUB_ID_CLAIM = "gh";

    private final JwtProperties properties;
    private final Clock clock;

    public JwtAccessTokenIssuer(JwtProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public IssuedAccessToken issue(UUID adminId, long githubId) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.getAccessTokenTtl());
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(adminId.toString())
                    .issuer(properties.getIssuer())
                    .claim(GITHUB_ID_CLAIM, githubId)
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(expiresAt))
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(properties.getSecret().getBytes(StandardCharsets.UTF_8)));
            return new IssuedAccessToken(jwt.serialize(), expiresAt);
        } catch (JOSEException e) {
            throw new IllegalStateException("Could not sign the session token", e);
        }
    }
}

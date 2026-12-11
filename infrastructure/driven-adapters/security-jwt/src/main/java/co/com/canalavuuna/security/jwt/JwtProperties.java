package co.com.canalavuuna.security.jwt;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuracion del token de sesion (prefijo {@code auth.jwt} en application.yaml).
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "auth.jwt")
public class JwtProperties {

    /** Secreto HS256: al menos 32 caracteres (el perfil prod se niega a arrancar con menos). */
    private String secret;
    private String issuer = "canal-avuuna-service";
    /** Sin refresh token: al vencer, se vuelve a entrar con GitHub (un clic). */
    private Duration accessTokenTtl = Duration.ofHours(12);
}

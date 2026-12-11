package co.com.canalavuuna.api.rest.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cookie que lleva el token de sesion del administrador (prefijo {@code app.session-cookie}).
 *
 * @param name     nombre de la cookie
 * @param secure   solo por HTTPS; obligatorio con el perfil prod, false en desarrollo (http://localhost)
 * @param sameSite {@code Lax} si front y back comparten sitio (mismo dominio raiz); {@code None} si estan en sitios
 *                 distintos (exige secure y algunos navegadores bloquean igual la cookie: ver README)
 * @param domain   dominio de la cookie; vacio = solo el host del back
 */
@ConfigurationProperties(prefix = "app.session-cookie")
public record SessionCookieProperties(String name, boolean secure, String sameSite, String domain) {

    public SessionCookieProperties {
        name = name == null || name.isBlank() ? "ca_session" : name;
        sameSite = sameSite == null || sameSite.isBlank() ? "Lax" : sameSite;
        domain = domain == null || domain.isBlank() ? null : domain;
    }
}

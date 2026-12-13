package co.com.canalavuuna.api.rest.auth;

import co.com.canalavuuna.model.site.gateways.SiteLinks;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Rutas del front a las que vuelve el navegador al terminar el login con GitHub. */
@Component
public class FrontendUrls implements SiteLinks {

    static final String ADMIN_HOME = "/admin";
    static final String LOGIN_ERROR = "/admin/login?error=";

    private final String baseUrl;

    public FrontendUrls(@Value("${app.frontend-url:http://localhost:9000}") String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /** Origen del front, sin barra final ("https://avuuna.pages.dev"). */
    public String base() {
        return baseUrl;
    }

    public String adminHome() {
        return baseUrl + ADMIN_HOME;
    }

    /** {@code reason} es un codigo fijo (not_allowed, oauth_failed), nunca texto que venga de la peticion. */
    public String loginError(String reason) {
        return baseUrl + LOGIN_ERROR + reason;
    }

    /** El mismo enlace del boton "Compartir": Discord lo despliega con las etiquetas Open Graph de ShareController. */
    @Override
    public String chapterShareUrl(String storySlug, String bookSlug, String chapterSlug) {
        return baseUrl + "/share/" + storySlug + "/" + bookSlug + "/" + chapterSlug;
    }
}

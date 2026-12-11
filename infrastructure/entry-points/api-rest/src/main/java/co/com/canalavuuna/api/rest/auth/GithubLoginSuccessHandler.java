package co.com.canalavuuna.api.rest.auth;

import co.com.canalavuuna.model.admin.AdminSession;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.model.admin.exceptions.AdminNotAllowedException;
import co.com.canalavuuna.usecase.admin.AuthenticateAdminUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Final del login con GitHub. Convierte el usuario OAuth en {@link GithubProfile}, pide al caso de uso la sesion
 * (que rechaza las cuentas fuera de la lista de permitidos) y deja el token en la cookie de sesion. La sesion HTTP que
 * Spring usa durante el intercambio OAuth (para el parametro {@code state}) se invalida: a partir de aqui solo cuenta
 * la cookie con el JWT.
 */
@Component
public class GithubLoginSuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(GithubLoginSuccessHandler.class);

    private final AuthenticateAdminUseCase authenticateAdmin;
    private final SessionCookies cookies;
    private final FrontendUrls frontend;

    public GithubLoginSuccessHandler(AuthenticateAdminUseCase authenticateAdmin, SessionCookies cookies,
                                     FrontendUrls frontend) {
        this.authenticateAdmin = authenticateAdmin;
        this.cookies = cookies;
        this.frontend = frontend;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        GithubProfile profile;
        try {
            profile = toProfile((OAuth2User) authentication.getPrincipal());
        } catch (RuntimeException e) {
            log.warn("GitHub returned an unexpected profile: {}", e.getMessage());
            response.sendRedirect(frontend.loginError("oauth_failed"));
            return;
        }
        try {
            AdminSession adminSession = authenticateAdmin.execute(profile);
            cookies.write(response, adminSession.accessToken());
            log.info("Admin login: github id {} ({})", profile.id(), profile.login());
            response.sendRedirect(frontend.adminHome());
        } catch (AdminNotAllowedException e) {
            log.warn("Rejected login from GitHub account not in the allow list: id {} ({})",
                    profile.id(), profile.login());
            cookies.clear(response);
            response.sendRedirect(frontend.loginError("not_allowed"));
        }
    }

    static GithubProfile toProfile(OAuth2User user) {
        Object id = user.getAttribute("id");
        if (!(id instanceof Number number)) {
            throw new IllegalArgumentException("missing numeric id");
        }
        return new GithubProfile(number.longValue(), user.getAttribute("login"), user.getAttribute("name"),
                user.getAttribute("avatar_url"));
    }
}

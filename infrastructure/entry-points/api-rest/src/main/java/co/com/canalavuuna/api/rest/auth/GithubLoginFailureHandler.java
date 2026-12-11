package co.com.canalavuuna.api.rest.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** El intercambio con GitHub fallo (acceso denegado por el usuario, state invalido, GitHub caido...). */
@Component
public class GithubLoginFailureHandler implements AuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(GithubLoginFailureHandler.class);

    private final FrontendUrls frontend;

    public GithubLoginFailureHandler(FrontendUrls frontend) {
        this.frontend = frontend;
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        log.warn("GitHub login failed: {}", exception.getMessage());
        response.sendRedirect(frontend.loginError("oauth_failed"));
    }
}

package co.com.canalavuuna.api.rest.admin;

import co.com.canalavuuna.api.rest.ResponseBuilder;
import co.com.canalavuuna.api.rest.admin.dto.AdminProfileResponse;
import co.com.canalavuuna.api.rest.auth.SessionCookies;
import co.com.canalavuuna.model.messages.MessagesEnum;
import co.com.canalavuuna.usecase.admin.GetCurrentAdminUseCase;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Sesion del administrador. El login empieza en {@code GET /oauth2/authorization/github} (lo resuelve Spring Security)
 * y termina en {@link co.com.canalavuuna.api.rest.auth.GithubLoginSuccessHandler}.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminSessionController {

    private final GetCurrentAdminUseCase getCurrentAdmin;
    private final SessionCookies cookies;

    public AdminSessionController(GetCurrentAdminUseCase getCurrentAdmin, SessionCookies cookies) {
        this.getCurrentAdmin = getCurrentAdmin;
        this.cookies = cookies;
    }

    @GetMapping("/me")
    public ResponseEntity<ResponseBuilder> me(Authentication authentication) {
        UUID adminId = UUID.fromString(authentication.getName());
        return ResponseBuilder.success(AdminProfileResponse.from(getCurrentAdmin.execute(adminId)),
                MessagesEnum.ADMIN_FETCHED);
    }

    @PostMapping("/logout")
    public ResponseEntity<ResponseBuilder> logout(HttpServletResponse response) {
        cookies.clear(response);
        return ResponseBuilder.success("", MessagesEnum.LOGOUT_OK);
    }
}

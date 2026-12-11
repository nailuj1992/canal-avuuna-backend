package co.com.canalavuuna.api.rest.security;

import co.com.canalavuuna.api.rest.Messages;
import co.com.canalavuuna.model.messages.MessagesEnum;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/**
 * Proteccion CSRF de la cookie de sesion. Las peticiones que modifican algo (POST, PUT, PATCH, DELETE) a
 * {@code /api/admin/**} que traen cabecera {@code Origin} deben venir de un origen permitido (el front). Los navegadores
 * siempre envian {@code Origin} en esas peticiones, asi que otra pagina no puede usar la cookie del administrador; los
 * clientes sin navegador (curl con Bearer) no envian cookie ni {@code Origin} y no se ven afectados.
 */
public class OriginCheckFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private static final String PROTECTED_PREFIX = "/api/admin/";

    private final List<String> allowedOrigins;

    public OriginCheckFilter(List<String> allowedOrigins) {
        this.allowedOrigins = List.copyOf(allowedOrigins);
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return SAFE_METHODS.contains(request.getMethod()) || !request.getRequestURI().startsWith(PROTECTED_PREFIX);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String origin = request.getHeader("Origin");
        if (origin != null && !allowedOrigins.contains(origin)) {
            MessagesEnum error = MessagesEnum.ORIGIN_NOT_ALLOWED;
            response.setStatus(error.getCode());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("{\"code\":\"" + error.getOperationCode() + "\",\"message\":\""
                    + jsonEscape(Messages.of(error)) + "\",\"data\":\"\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private static String jsonEscape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

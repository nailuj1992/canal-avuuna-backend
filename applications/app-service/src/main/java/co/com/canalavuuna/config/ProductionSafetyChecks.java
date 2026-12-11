package co.com.canalavuuna.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Condiciones que la aplicacion exige para arrancar con el perfil {@code prod}. Separadas de Spring para poder
 * probarlas sin levantar el contexto.
 */
final class ProductionSafetyChecks {

    /** HS256 necesita una clave de al menos 256 bits. */
    static final int MIN_JWT_SECRET_LENGTH = 32;

    private ProductionSafetyChecks() {
    }

    record Settings(String jwtSecret, boolean secureCookie, boolean allowListEmpty, String publicUrl,
                    String frontendUrl, String githubClientId, String githubClientSecret) {
    }

    static List<String> problems(Settings s) {
        List<String> problems = new ArrayList<>();
        if (s.jwtSecret() == null || s.jwtSecret().length() < MIN_JWT_SECRET_LENGTH) {
            problems.add("AUTH_JWT_SECRET must have at least " + MIN_JWT_SECRET_LENGTH + " characters");
        }
        if (!s.secureCookie()) {
            problems.add("SESSION_COOKIE_SECURE must be true: without Secure the session cookie also travels over "
                    + "plain HTTP");
        }
        if (s.allowListEmpty()) {
            problems.add("ADMIN_ALLOWED_GITHUB_IDS is empty: nobody could administer the site");
        }
        if (!isHttps(s.publicUrl())) {
            problems.add("PUBLIC_URL must be an https:// URL (it builds the GitHub OAuth callback)");
        }
        if (!isHttps(s.frontendUrl())) {
            problems.add("FRONTEND_URL must be an https:// URL");
        }
        if (isBlank(s.githubClientId()) || isBlank(s.githubClientSecret())) {
            problems.add("GITHUB_CLIENT_ID and GITHUB_CLIENT_SECRET are required");
        }
        return problems;
    }

    private static boolean isHttps(String url) {
        return url != null && url.startsWith("https://");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

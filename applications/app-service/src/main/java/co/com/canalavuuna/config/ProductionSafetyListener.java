package co.com.canalavuuna.config;

import co.com.canalavuuna.security.allowlist.ConfiguredAdminAllowList;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Profiles;

import java.util.List;

/**
 * Con el perfil {@code prod} (la imagen Docker lo activa) la aplicacion se niega a arrancar con configuracion de
 * desarrollo: ver ProductionSafetyChecks. Corre al preparar el entorno, antes de crear cualquier bean, para
 * que una configuracion invalida no llegue a conectarse a la base de datos ni a ejecutar migraciones.
 */
public class ProductionSafetyListener implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        ConfigurableEnvironment env = event.getEnvironment();
        if (!env.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        List<String> problems;
        try {
            problems = ProductionSafetyChecks.problems(settings(env));
        } catch (IllegalArgumentException e) {
            problems = List.of(e.getMessage());
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Configuration not fit for production: " + String.join("; ", problems));
        }
    }

    static ProductionSafetyChecks.Settings settings(ConfigurableEnvironment env) {
        return new ProductionSafetyChecks.Settings(
                env.getProperty("auth.jwt.secret", ""),
                env.getProperty("app.session-cookie.secure", Boolean.class, false),
                ConfiguredAdminAllowList.parse(env.getProperty("app.admin.allowed-github-ids", "")).isEmpty(),
                env.getProperty("app.public-url", ""),
                env.getProperty("app.frontend-url", ""),
                env.getProperty("spring.security.oauth2.client.registration.github.client-id", ""),
                env.getProperty("spring.security.oauth2.client.registration.github.client-secret", ""));
    }
}

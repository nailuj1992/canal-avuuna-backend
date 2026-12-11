package co.com.canalavuuna.model.admin;

import co.com.canalavuuna.model.AggregateRoot;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * Administrador del sitio: una cuenta de GitHub incluida en la lista de permitidos que ya inicio sesion al menos una
 * vez. El registro existe para auditar quien edito el contenido y para mostrar su nombre y avatar en el panel; el
 * permiso en si lo da la lista ({@link co.com.canalavuuna.model.admin.gateways.AdminAllowList}), no esta tabla.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class AdminUser extends AggregateRoot {

    private final UUID id;
    private final long githubId;
    private String githubLogin;
    private String displayName;
    private String avatarUrl;
    private final Instant createdAt;
    private Instant lastLoginAt;

    /** Primer inicio de sesion de una cuenta permitida. */
    public static AdminUser firstLogin(UUID id, GithubProfile profile, Instant now) {
        return AdminUser.builder()
                .id(id)
                .githubId(profile.id())
                .githubLogin(profile.login())
                .displayName(profile.displayName())
                .avatarUrl(profile.avatarUrl())
                .createdAt(now)
                .lastLoginAt(now)
                .build();
    }

    /** Inicio de sesion posterior: refresca los datos visibles del perfil, que pueden haber cambiado en GitHub. */
    public void recordLogin(GithubProfile profile, Instant now) {
        if (profile.id() != githubId) {
            throw new IllegalArgumentException("The profile belongs to another GitHub account");
        }
        this.githubLogin = profile.login();
        this.displayName = profile.displayName();
        this.avatarUrl = profile.avatarUrl();
        this.lastLoginAt = now;
    }
}

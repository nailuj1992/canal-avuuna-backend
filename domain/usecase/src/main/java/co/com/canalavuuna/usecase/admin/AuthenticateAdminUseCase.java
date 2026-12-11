package co.com.canalavuuna.usecase.admin;

import co.com.canalavuuna.model.admin.AdminSession;
import co.com.canalavuuna.model.admin.AdminUser;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.model.admin.exceptions.AdminNotAllowedException;
import co.com.canalavuuna.model.admin.gateways.AccessTokenIssuer;
import co.com.canalavuuna.model.admin.gateways.AdminAllowList;
import co.com.canalavuuna.model.admin.gateways.AdminUserRepository;
import co.com.canalavuuna.model.shared.gateways.IdGenerator;

import java.time.Clock;
import java.time.Instant;

/**
 * Cierra el login con GitHub: si la cuenta esta en la lista de permitidos registra (o actualiza) al administrador y
 * emite su token de sesion. Una cuenta que no esta en la lista se rechaza <b>antes</b> de guardar nada.
 */
public class AuthenticateAdminUseCase {

    private final AdminAllowList allowList;
    private final AdminUserRepository repository;
    private final AccessTokenIssuer tokenIssuer;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public AuthenticateAdminUseCase(AdminAllowList allowList, AdminUserRepository repository,
                                    AccessTokenIssuer tokenIssuer, IdGenerator idGenerator, Clock clock) {
        this.allowList = allowList;
        this.repository = repository;
        this.tokenIssuer = tokenIssuer;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public AdminSession execute(GithubProfile profile) {
        if (!allowList.allows(profile.id())) {
            throw new AdminNotAllowedException();
        }
        Instant now = clock.instant();
        AdminUser admin = repository.findByGithubId(profile.id())
                .map(existing -> {
                    existing.recordLogin(profile, now);
                    return existing;
                })
                .orElseGet(() -> AdminUser.firstLogin(idGenerator.newId(), profile, now));
        AdminUser saved = repository.save(admin);
        return new AdminSession(saved, tokenIssuer.issue(saved.getId(), saved.getGithubId()));
    }
}

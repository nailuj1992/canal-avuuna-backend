package co.com.canalavuuna.usecase.admin;

import co.com.canalavuuna.model.admin.AdminUser;
import co.com.canalavuuna.model.admin.exceptions.AdminNotAllowedException;
import co.com.canalavuuna.model.admin.exceptions.AdminNotFoundException;
import co.com.canalavuuna.model.admin.gateways.AdminAllowList;
import co.com.canalavuuna.model.admin.gateways.AdminUserRepository;

import java.util.UUID;

/**
 * Devuelve el administrador de la sesion. Vuelve a consultar la lista de permitidos: si una cuenta se retira de la
 * lista, sus sesiones abiertas dejan de servir en la siguiente peticion en lugar de esperar a que venza el token.
 */
public class GetCurrentAdminUseCase {

    private final AdminUserRepository repository;
    private final AdminAllowList allowList;

    public GetCurrentAdminUseCase(AdminUserRepository repository, AdminAllowList allowList) {
        this.repository = repository;
        this.allowList = allowList;
    }

    public AdminUser execute(UUID adminId) {
        AdminUser admin = repository.findById(adminId).orElseThrow(AdminNotFoundException::new);
        if (!allowList.allows(admin.getGithubId())) {
            throw new AdminNotAllowedException();
        }
        return admin;
    }
}

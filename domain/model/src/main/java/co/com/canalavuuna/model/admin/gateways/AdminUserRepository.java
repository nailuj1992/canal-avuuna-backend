package co.com.canalavuuna.model.admin.gateways;

import co.com.canalavuuna.model.admin.AdminUser;

import java.util.Optional;
import java.util.UUID;

public interface AdminUserRepository {

    Optional<AdminUser> findById(UUID id);

    Optional<AdminUser> findByGithubId(long githubId);

    AdminUser save(AdminUser admin);
}

package co.com.canalavuuna.persistence.admin;

import co.com.canalavuuna.model.admin.AdminUser;
import co.com.canalavuuna.model.admin.gateways.AdminUserRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Repository
public class AdminUserRepositoryAdapter implements AdminUserRepository {

    private final AdminUserJpaRepository jpa;

    public AdminUserRepositoryAdapter(AdminUserJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AdminUser> findById(UUID id) {
        return jpa.findById(id).map(AdminUserRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AdminUser> findByGithubId(long githubId) {
        return jpa.findByGithubId(githubId).map(AdminUserRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public AdminUser save(AdminUser admin) {
        AdminUserEntity entity = jpa.findById(admin.getId()).orElseGet(AdminUserEntity::new);
        entity.setId(admin.getId());
        entity.setGithubId(admin.getGithubId());
        entity.setGithubLogin(admin.getGithubLogin());
        entity.setDisplayName(admin.getDisplayName());
        entity.setAvatarUrl(admin.getAvatarUrl());
        entity.setCreatedAt(admin.getCreatedAt());
        entity.setLastLoginAt(admin.getLastLoginAt());
        return toDomain(jpa.save(entity));
    }

    static AdminUser toDomain(AdminUserEntity entity) {
        return AdminUser.builder()
                .id(entity.getId())
                .githubId(entity.getGithubId())
                .githubLogin(entity.getGithubLogin())
                .displayName(entity.getDisplayName())
                .avatarUrl(entity.getAvatarUrl())
                .createdAt(entity.getCreatedAt())
                .lastLoginAt(entity.getLastLoginAt())
                .build();
    }
}

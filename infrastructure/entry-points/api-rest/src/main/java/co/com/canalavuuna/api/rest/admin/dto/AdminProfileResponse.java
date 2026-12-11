package co.com.canalavuuna.api.rest.admin.dto;

import co.com.canalavuuna.model.admin.AdminUser;

import java.time.Instant;
import java.util.UUID;

public record AdminProfileResponse(UUID id, long githubId, String githubLogin, String displayName, String avatarUrl,
                                   Instant lastLoginAt) {

    public static AdminProfileResponse from(AdminUser admin) {
        return new AdminProfileResponse(admin.getId(), admin.getGithubId(), admin.getGithubLogin(),
                admin.getDisplayName(), admin.getAvatarUrl(), admin.getLastLoginAt());
    }
}

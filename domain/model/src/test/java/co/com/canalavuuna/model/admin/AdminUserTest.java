package co.com.canalavuuna.model.admin;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminUserTest {

    private static final Instant T0 = Instant.parse("2026-12-10T10:00:00Z");

    @Test
    void firstLoginCopiesTheProfile() {
        AdminUser admin = AdminUser.firstLogin(UUID.randomUUID(),
                new GithubProfile(42, "avuuna", "Avuuna", "https://avatars/42"), T0);

        assertThat(admin.getGithubId()).isEqualTo(42);
        assertThat(admin.getDisplayName()).isEqualTo("Avuuna");
        assertThat(admin.getCreatedAt()).isEqualTo(T0);
        assertThat(admin.getLastLoginAt()).isEqualTo(T0);
    }

    @Test
    void laterLoginRefreshesVisibleDataButKeepsCreationDate() {
        AdminUser admin = AdminUser.firstLogin(UUID.randomUUID(), new GithubProfile(42, "old", null, null), T0);
        Instant later = T0.plusSeconds(3600);

        admin.recordLogin(new GithubProfile(42, "new-login", null, "https://avatars/new"), later);

        assertThat(admin.getGithubLogin()).isEqualTo("new-login");
        assertThat(admin.getDisplayName()).isEqualTo("new-login");
        assertThat(admin.getAvatarUrl()).isEqualTo("https://avatars/new");
        assertThat(admin.getCreatedAt()).isEqualTo(T0);
        assertThat(admin.getLastLoginAt()).isEqualTo(later);
    }

    @Test
    void loginWithAnotherAccountIsRejected() {
        AdminUser admin = AdminUser.firstLogin(UUID.randomUUID(), new GithubProfile(42, "a", null, null), T0);

        assertThatThrownBy(() -> admin.recordLogin(new GithubProfile(43, "b", null, null), T0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void profileRequiresPositiveIdAndLogin() {
        assertThatThrownBy(() -> new GithubProfile(0, "a", null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GithubProfile(1, " ", null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new GithubProfile(1, "a", "  ", " ").name()).isNull();
    }
}

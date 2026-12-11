package co.com.canalavuuna.usecase.admin;

import co.com.canalavuuna.model.admin.AdminSession;
import co.com.canalavuuna.model.admin.AdminUser;
import co.com.canalavuuna.model.admin.GithubProfile;
import co.com.canalavuuna.model.admin.IssuedAccessToken;
import co.com.canalavuuna.model.admin.exceptions.AdminNotAllowedException;
import co.com.canalavuuna.model.admin.exceptions.AdminNotFoundException;
import co.com.canalavuuna.model.admin.gateways.AdminUserRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthenticateAdminUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final long ALLOWED = 1001;

    private final InMemoryAdmins repository = new InMemoryAdmins();
    private final Set<Long> allowList = new java.util.HashSet<>(Set.of(ALLOWED));
    private final AuthenticateAdminUseCase useCase = new AuthenticateAdminUseCase(
            allowList::contains, repository,
            (adminId, githubId) -> new IssuedAccessToken("token-" + adminId + "-" + githubId, NOW.plusSeconds(60)),
            UUID::randomUUID, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void allowedAccountGetsRegisteredAndASession() {
        AdminSession session = useCase.execute(new GithubProfile(ALLOWED, "avuuna", "Avuuna", null));

        assertThat(repository.byId).hasSize(1);
        assertThat(session.admin().getGithubId()).isEqualTo(ALLOWED);
        assertThat(session.accessToken().token()).endsWith("-" + ALLOWED);
    }

    @Test
    void secondLoginReusesTheSameAdmin() {
        UUID first = useCase.execute(new GithubProfile(ALLOWED, "avuuna", null, null)).admin().getId();
        AdminSession second = useCase.execute(new GithubProfile(ALLOWED, "renamed", null, null));

        assertThat(repository.byId).hasSize(1);
        assertThat(second.admin().getId()).isEqualTo(first);
        assertThat(second.admin().getGithubLogin()).isEqualTo("renamed");
    }

    @Test
    void accountOutsideTheAllowListIsRejectedBeforeSavingAnything() {
        assertThatThrownBy(() -> useCase.execute(new GithubProfile(999, "intruder", null, null)))
                .isInstanceOf(AdminNotAllowedException.class);
        assertThat(repository.byId).isEmpty();
    }

    @Test
    void currentAdminStopsWorkingOnceRemovedFromTheAllowList() {
        UUID id = useCase.execute(new GithubProfile(ALLOWED, "avuuna", null, null)).admin().getId();
        GetCurrentAdminUseCase current = new GetCurrentAdminUseCase(repository, allowList::contains);

        assertThat(current.execute(id).getGithubId()).isEqualTo(ALLOWED);

        allowList.remove(ALLOWED);
        assertThatThrownBy(() -> current.execute(id)).isInstanceOf(AdminNotAllowedException.class);
        assertThatThrownBy(() -> current.execute(UUID.randomUUID())).isInstanceOf(AdminNotFoundException.class);
    }

    static class InMemoryAdmins implements AdminUserRepository {
        final Map<UUID, AdminUser> byId = new HashMap<>();

        @Override
        public Optional<AdminUser> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<AdminUser> findByGithubId(long githubId) {
            return byId.values().stream().filter(a -> a.getGithubId() == githubId).findFirst();
        }

        @Override
        public AdminUser save(AdminUser admin) {
            byId.put(admin.getId(), admin);
            return admin;
        }
    }
}

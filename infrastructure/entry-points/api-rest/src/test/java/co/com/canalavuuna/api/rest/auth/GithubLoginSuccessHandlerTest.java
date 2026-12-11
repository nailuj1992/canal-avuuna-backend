package co.com.canalavuuna.api.rest.auth;

import co.com.canalavuuna.model.admin.GithubProfile;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GithubLoginSuccessHandlerTest {

    @Test
    void mapsGithubAttributes() {
        DefaultOAuth2User user = new DefaultOAuth2User(List.of(),
                Map.of("id", 12345, "login", "avuuna", "name", "Avuuna", "avatar_url", "https://a/1"), "login");

        GithubProfile profile = GithubLoginSuccessHandler.toProfile(user);

        assertThat(profile).isEqualTo(new GithubProfile(12345, "avuuna", "Avuuna", "https://a/1"));
    }

    @Test
    void rejectsProfileWithoutNumericId() {
        DefaultOAuth2User user = new DefaultOAuth2User(List.of(), Map.of("id", "x", "login", "a"), "login");

        assertThatThrownBy(() -> GithubLoginSuccessHandler.toProfile(user))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

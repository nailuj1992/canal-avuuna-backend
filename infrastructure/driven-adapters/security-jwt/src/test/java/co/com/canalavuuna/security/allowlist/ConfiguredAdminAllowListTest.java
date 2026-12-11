package co.com.canalavuuna.security.allowlist;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConfiguredAdminAllowListTest {

    @Test
    void parsesCommaSeparatedIds() {
        ConfiguredAdminAllowList list = ConfiguredAdminAllowList.parse(" 123, 456 ,");

        assertThat(list.allows(123)).isTrue();
        assertThat(list.allows(456)).isTrue();
        assertThat(list.allows(789)).isFalse();
        assertThat(list.isEmpty()).isFalse();
    }

    @Test
    void blankMeansEmpty() {
        assertThat(ConfiguredAdminAllowList.parse("").isEmpty()).isTrue();
        assertThat(ConfiguredAdminAllowList.parse(null).isEmpty()).isTrue();
    }

    @Test
    void loginsInsteadOfIdsFailFast() {
        assertThatThrownBy(() -> ConfiguredAdminAllowList.parse("123,avuuna"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("avuuna");
        assertThatThrownBy(() -> ConfiguredAdminAllowList.parse("-5")).isInstanceOf(IllegalArgumentException.class);
    }
}

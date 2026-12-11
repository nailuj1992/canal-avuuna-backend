package co.com.canalavuuna.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProductionSafetyChecksTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void productionSettingsPass() {
        assertThat(ProductionSafetyChecks.problems(new ProductionSafetyChecks.Settings(SECRET, true, false,
                "https://api.example", "https://canal.example", "id", "secret"))).isEmpty();
    }

    @Test
    void developmentSettingsAreRejectedWithEveryReason() {
        assertThat(ProductionSafetyChecks.problems(new ProductionSafetyChecks.Settings("short", false, true,
                "http://localhost:8080", "http://localhost:9000", "", null)))
                .hasSize(6);
    }
}

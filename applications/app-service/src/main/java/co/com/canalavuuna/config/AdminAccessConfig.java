package co.com.canalavuuna.config;

import co.com.canalavuuna.api.rest.auth.SessionCookies;
import co.com.canalavuuna.security.allowlist.ConfiguredAdminAllowList;
import co.com.canalavuuna.security.jwt.JwtAuthenticationFilter;
import co.com.canalavuuna.security.jwt.JwtProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class AdminAccessConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public ConfiguredAdminAllowList adminAllowList(@Value("${app.admin.allowed-github-ids:}") String githubIds) {
        return ConfiguredAdminAllowList.parse(githubIds);
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(JwtProperties properties,
                                                           ConfiguredAdminAllowList allowList,
                                                           SessionCookies cookies, Clock clock) {
        return new JwtAuthenticationFilter(properties, allowList, cookies.name(), clock);
    }
}

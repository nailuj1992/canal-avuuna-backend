package co.com.canalavuuna.config;

import co.com.canalavuuna.api.rest.RequestIdFilter;
import co.com.canalavuuna.api.rest.auth.GithubLoginFailureHandler;
import co.com.canalavuuna.api.rest.auth.GithubLoginSuccessHandler;
import co.com.canalavuuna.api.rest.security.OriginCheckFilter;
import co.com.canalavuuna.security.jwt.JwtAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Seguridad del servicio.
 * <ul>
 *   <li>{@code /api/public/**}: lectura sin sesion.</li>
 *   <li>{@code /api/admin/**}: rol ADMIN, que da {@link JwtAuthenticationFilter} a partir de la cookie de sesion.</li>
 *   <li>{@code /oauth2/authorization/github} y {@code /login/oauth2/code/github}: el login con GitHub. Es lo unico que
 *       usa la sesion HTTP (Spring guarda ahi el {@code state} del intercambio OAuth); el contexto de seguridad nunca
 *       se guarda en la sesion, asi que una cookie JSESSIONID no autentica nada.</li>
 *   <li>Cualquier otra ruta se rechaza.</li>
 * </ul>
 * 401 = sin sesion o token invalido/vencido; 403 = sesion valida sin permiso.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final List<String> allowedOrigins;

    public SecurityConfig(@Value("${app.cors.allowed-origins:http://localhost:9000}") List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtAuthenticationFilter jwtAuthenticationFilter,
                                                   GithubLoginSuccessHandler successHandler,
                                                   GithubLoginFailureHandler failureHandler) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                // CSRF: la cookie de sesion es SameSite y, ademas, OriginCheckFilter exige un Origin permitido en
                // las escrituras a /api/admin/**. El token CSRF de Spring no aplica a una API JSON sin formularios.
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .securityContext(context -> context
                        .securityContextRepository(new RequestAttributeSecurityContextRepository()))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/oauth2/**", "/login/oauth2/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/public/**").permitAll()
                        // Avisos de Twitch (EventSub): sin sesion, pero firmados; el controlador comprueba la firma.
                        .requestMatchers(HttpMethod.POST, "/api/public/twitch/eventsub").permitAll()
                        // Vista previa al compartir (Open Graph) y sitemap: HTML/XML publico, sin sesion.
                        .requestMatchers(HttpMethod.GET, "/share/**", "/sitemap.xml").permitAll()
                        // Cerrar sesion debe funcionar aunque el token ya haya vencido: solo borra la cookie.
                        .requestMatchers(HttpMethod.POST, "/api/admin/logout").permitAll()
                        .requestMatchers("/api/admin/**").hasRole(JwtAuthenticationFilter.ADMIN_ROLE)
                        .anyRequest().denyAll())
                .oauth2Login(oauth -> oauth
                        .successHandler(successHandler)
                        .failureHandler(failureHandler))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new OriginCheckFilter(allowedOrigins), JwtAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public FilterRegistrationBean<RequestIdFilter> requestIdFilter() {
        FilterRegistrationBean<RequestIdFilter> registration = new FilterRegistrationBean<>(new RequestIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    /** El filtro JWT solo debe correr dentro de la cadena de seguridad, no ademas como filtro de servlet. */
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    private CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        // Content-Disposition: el panel descarga respaldos y exportaciones y lee de ahi el nombre del archivo.
        configuration.setExposedHeaders(List.of(RequestIdFilter.HEADER, "Retry-After", "Content-Disposition"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}

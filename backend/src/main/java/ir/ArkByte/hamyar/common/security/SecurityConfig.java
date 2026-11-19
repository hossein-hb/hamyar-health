package ir.ArkByte.hamyar.common.security;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.common.exception.ErrorCodes;
import ir.ArkByte.hamyar.common.exception.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/**
 * Stateless security wiring of the REST API.
 *
 * <p>Publicly reachable: registration, login, refresh, the specialty list and the public doctor
 * surface (search, nearby, profile, slots, next-available, reviews). Everything else needs a valid
 * access token; role rules live on the controller methods as {@code @PreAuthorize} expressions so
 * they stay next to the endpoint they guard.</p>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAccessTokenIssuer accessTokenIssuer;
    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final String allowedOrigin;

    public SecurityConfig(JwtAccessTokenIssuer accessTokenIssuer, Clock clock,
                          ObjectMapper objectMapper,
                          @Value("${hamyar.cors.allowed-origin:http://localhost:5173}")
                          String allowedOrigin) {
        this.accessTokenIssuer = accessTokenIssuer;
        this.clock = clock;
        this.objectMapper = objectMapper;
        this.allowedOrigin = allowedOrigin;
    }

    /**
     * The filter is a bean of this configuration rather than a {@code @Component} so Spring Boot
     * does not also register it in the servlet chain, where it would run twice.
     */
    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter() {
        return new JwtAuthenticationFilter(accessTokenIssuer, clock);
    }

    @Bean
    public SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.POST, "/auth/register", "/auth/doctor/register",
                                "/auth/login", "/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.GET, "/specialties").permitAll()
                        .requestMatchers("/doctors/me/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/doctors", "/doctors/nearby",
                                "/doctors/*", "/doctors/*/slots", "/doctors/*/next-available",
                                "/doctors/*/reviews").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) ->
                                writeError(response, HttpServletResponse.SC_UNAUTHORIZED,
                                        ErrorCodes.INVALID_TOKEN,
                                        "برای دسترسی به این بخش باید وارد شوید"))
                        .accessDeniedHandler((request, response, exception) ->
                                writeError(response, HttpServletResponse.SC_FORBIDDEN,
                                        ErrorCodes.FORBIDDEN,
                                        "شما به این بخش دسترسی ندارید")))
                .addFilterBefore(jwtAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(allowedOrigin));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setExposedHeaders(List.of("Location"));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    private void writeError(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(
                new ErrorResponse(Instant.now(), status, code, message, List.of())));
    }
}

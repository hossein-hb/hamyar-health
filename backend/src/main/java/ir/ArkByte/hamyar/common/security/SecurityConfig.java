package ir.ArkByte.hamyar.common.security;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.common.exception.ErrorCodes;
import ir.ArkByte.hamyar.common.exception.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/**
 * Stateless security wiring of the REST API.
 *
 * <p>Publicly reachable: CSRF bootstrap, registration, login, refresh, the specialty list, the public doctor
 * surface (search, nearby, profile, slots, next-available, reviews) and the read-only OpenAPI
 * document and Swagger UI. Everything else needs a valid access token; role rules live on the
 * controller methods as {@code @PreAuthorize} expressions so they stay next to the endpoint they
 * guard.</p>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /** Loopback front-end origins that the {@code dev} profile always trusts. */
    private static final List<String> DEV_ORIGINS =
            List.of("http://localhost:5173", "http://127.0.0.1:5173");

    /** Path of the JaaS webhook endpoint, matched exactly and for {@code POST} only. */
    private static final String JAAS_WEBHOOK_PATH = "/webhooks/jaas";

    private final JwtAccessTokenIssuer accessTokenIssuer;
    private final AccessTokenStore accessTokenStore;
    private final ActiveUserDirectory activeUserDirectory;
    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final List<String> allowedOrigins;
    private final boolean allowCredentials;
        private final boolean secureCookies;
        private final String cookieSameSite;

    public SecurityConfig(JwtAccessTokenIssuer accessTokenIssuer,
                          AccessTokenStore accessTokenStore,
                          ActiveUserDirectory activeUserDirectory, Clock clock,
                          ObjectMapper objectMapper,
                          Environment environment,
                          @Value("${hamyar.cors.allowed-origin:http://localhost:5173,http://127.0.0.1:5173}")
                          String allowedOriginsProperty,
                          @Value("${hamyar.cors.allow-credentials:true}") boolean allowCredentials,
                          @Value("${hamyar.auth.cookie-secure:false}") boolean secureCookies,
                          @Value("${hamyar.auth.cookie-same-site:Lax}") String cookieSameSite) {
        this.accessTokenIssuer = accessTokenIssuer;
        this.accessTokenStore = accessTokenStore;
        this.activeUserDirectory = activeUserDirectory;
        this.clock = clock;
        this.objectMapper = objectMapper;
        this.allowedOrigins = parseAllowedOrigins(allowedOriginsProperty,
                environment.matchesProfiles("dev"));
        this.allowCredentials = allowCredentials;
        this.secureCookies = secureCookies;
        this.cookieSameSite = cookieSameSite;
    }

    /**
     * The comma-separated {@code hamyar.cors.allowed-origin} list as exact origins, in declaration
     * order. The {@code dev} profile adds both loopback front-ends so a local Vite server works
     * whichever host name it is opened under.
     *
     * <p>A wildcard is refused outright: browsers reject it together with credentials, and
     * reflecting any origin while sending cookies or tokens is a cross-site request forgery
     * enabler. An empty list is refused too, because it would silently break every browser
     * client.</p>
     */
    private static List<String> parseAllowedOrigins(String property, boolean devProfileActive) {
        List<String> origins = new ArrayList<>();
        if (property != null) {
            for (String candidate : property.split(",")) {
                String origin = candidate.trim();
                if (origin.isEmpty()) {
                    continue;
                }
                if ("*".equals(origin)) {
                    throw new IllegalStateException(
                            "hamyar.cors.allowed-origin must not be * while credentials are allowed");
                }
                if (!origins.contains(origin)) {
                    origins.add(origin);
                }
            }
        }
        if (devProfileActive) {
            for (String origin : DEV_ORIGINS) {
                if (!origins.contains(origin)) {
                    origins.add(origin);
                }
            }
        }
        if (origins.isEmpty()) {
            throw new IllegalStateException(
                    "hamyar.cors.allowed-origin must list at least one front-end origin");
        }
        return List.copyOf(origins);
    }

    /**
     * Matches exactly {@code POST /webhooks/jaas}: the only route that is exempt from CSRF and
     * reachable without a session. It is spelled out instead of a prefix pattern so no other path
     * can fall under it, and it is used for both rules so the two can never disagree.
     */
    private static RequestMatcher jaasWebhookRequest() {
        return request -> "POST".equalsIgnoreCase(request.getMethod())
                && JAAS_WEBHOOK_PATH.equals(pathWithinApplication(request));
    }

    /**
     * Path below the context path. {@code getServletPath()} is empty under {@code MockMvc} and
     * depends on the servlet mapping, so the request URI is stripped of its context path instead.
     */
    private static String pathWithinApplication(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (uri == null) {
            return "";
        }
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }

    /**
     * The filter is a bean of this configuration rather than a {@code @Component} so Spring Boot
     * does not also register it in the servlet chain, where it would run twice.
     */
    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter() {
        return new JwtAuthenticationFilter(accessTokenIssuer, accessTokenStore, activeUserDirectory,
                clock);
    }

    @Bean
    public SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        CookieCsrfTokenRepository csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        // Session cookie with no Max-Age on purpose: the stateless JWT flow keeps XSRF-TOKEN
        // alive across login, refresh/reload and logout so each mutation can send the same
        // double-submit pair; the server does not expire this cookie on logout.
        csrfTokenRepository.setCookieCustomizer(cookie -> cookie
                .path("/")
                .secure(secureCookies)
                .sameSite(cookieSameSite));
        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        // The API is stateless (JWT cookies, no HTTP session), so every request
                        // authenticates again in the JWT filter. Spring Security's default
                        // session strategy for CSRF (CsrfAuthenticationStrategy) would then treat
                        // each authenticated request as a new login and expire XSRF-TOKEN; the
                        // next mutation would carry an unmatched header and fail with 403
                        // AUTH-011. A no-op strategy keeps the double-submit pair stable for
                        // login, refresh/reload and logout without weakening CSRF validation.
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy())
                        // JaaS signs its webhook body and has no Hamyar session, so it cannot send
                        // a CSRF token. Only this one route is exempt: every other state-changing
                        // request still needs the double-submit cookie and header pair.
                        .ignoringRequestMatchers(jaasWebhookRequest()))
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                // Only same-origin resources may load; the bundled page at "/" uses inline
                // style and script, which JSON responses never reference.
                .headers(headers -> headers
                        .frameOptions(frame -> frame.deny())
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; style-src 'self' 'unsafe-inline'; "
                                        + "script-src 'self' 'unsafe-inline'; "
                                        + "frame-ancestors 'none'")))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        // API documentation: the OpenAPI document and Swagger UI are read-only and
                        // expose no data of any account, so they need no session.
                        .requestMatchers("/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**").permitAll()
                        // The bundled utility page that drives the three-step auth flows.
                        .requestMatchers(HttpMethod.GET, "/", "/index.html").permitAll()
.requestMatchers(HttpMethod.GET, "/auth/csrf").permitAll()
// The voice-assistant page; inline scripts are needed for the browser
                        // Web Speech recognition handlers, so its CSP allows them.
                        .requestMatchers(HttpMethod.GET, "/assistant.html").permitAll()

                        .requestMatchers(HttpMethod.POST, "/auth/register", "/auth/doctor/register",
                                "/auth/register/send-code", "/auth/register/verify-code",
                                "/auth/password/send-code", "/auth/password/verify-code",
                                "/auth/password/reset", "/auth/login", "/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.GET, "/specialties").permitAll()
                        // Geography reference used by the public doctor filters (phase 3.5).
                        .requestMatchers(HttpMethod.GET, "/locations/provinces",
                                "/locations/provinces/*/cities", "/locations/cities/*/districts").permitAll()
                        // JaaS webhooks: authenticated by the HMAC signature of the body, not by
                        // a Hamyar account, so the route is public. The controller refuses every
                        // delivery whose signature does not verify.
                        .requestMatchers(HttpMethod.POST, "/webhooks/jaas").permitAll()
                        .requestMatchers("/doctors/me/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/doctors", "/doctors/nearby",
                                "/doctors/*", "/doctors/*/slots", "/doctors/*/next-available",
                                "/doctors/*/reviews").permitAll()
                        // A gateway redirects/calls back without the user's JWT. GET is already
                        // CSRF-safe; only this exact callback route is public.
                        .requestMatchers(HttpMethod.GET, "/payments/callback").permitAll()
                        // User-side support tickets: only patients and doctors. Administrator
                        // ticket operations live under /admin/tickets and are guarded by ADMIN.
                        .requestMatchers("/tickets", "/tickets/**").hasAnyRole("PATIENT", "DOCTOR")
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) ->
                                writeError(response, HttpServletResponse.SC_UNAUTHORIZED,
                                        ErrorCodes.INVALID_TOKEN,
                                        "برای دسترسی به این بخش باید وارد شوید"))
                        .accessDeniedHandler(this::writeAccessDenied))
                .addFilterBefore(jwtAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-XSRF-TOKEN", "Idempotency-Key"));
        configuration.setExposedHeaders(List.of("Location"));
        configuration.setAllowCredentials(allowCredentials);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /**
     * A rejected state-changing request. A missing or stale CSRF token reaches this handler as a
     * {@link CsrfException} as well, so it is reported on its own: the caller of a public endpoint
     * then learns that the token is what is missing instead of looking for a role rule that does
     * not exist. The status and the code stay the same, so the contract does not change.
     */
    private void writeAccessDenied(HttpServletRequest request, HttpServletResponse response,
                                   AccessDeniedException exception) throws IOException {
        if (exception instanceof CsrfException) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN, ErrorCodes.FORBIDDEN,
                    "توکن امنیتی (CSRF) درخواست معتبر نیست؛ ابتدا GET /auth/csrf را صدا بزنید و "
                            + "مقدار token را همراه با کوکی XSRF-TOKEN در هدر X-XSRF-TOKEN بفرستید");
            return;
        }
        writeError(response, HttpServletResponse.SC_FORBIDDEN, ErrorCodes.FORBIDDEN,
                "شما به این بخش دسترسی ندارید");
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

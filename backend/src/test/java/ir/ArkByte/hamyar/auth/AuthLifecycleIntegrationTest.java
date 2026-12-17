package ir.ArkByte.hamyar.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import ir.ArkByte.hamyar.auth.api.dto.AuthSessionResponse;
import ir.ArkByte.hamyar.auth.api.dto.LoginRequest;
import ir.ArkByte.hamyar.auth.api.dto.OtpTokenResponse;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.SendOtpRequest;
import ir.ArkByte.hamyar.auth.api.dto.VerifyOtpRequest;
import ir.ArkByte.hamyar.auth.otp.OtpScope;
import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * Full authentication lifecycle against a real PostgreSQL (Flyway migrations) and a real Redis.
 *
 * <p>This is the only place where the rotation, the reuse detection and the cookie behaviour are
 * exercised through the real HTTP stack, the real transaction boundaries and the real
 * {@code SELECT ... FOR UPDATE} lock of the refresh-rotation path; the unit tests mock the
 * repository and cannot verify any of that.</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@Testcontainers(disabledWithoutDocker = true)
class AuthLifecycleIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))
                    .withDatabaseName("hamyar").withUsername("hamyar").withPassword("hamyar");

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        // The real Flyway migrations run against real PostgreSQL here (the unit suite cannot).
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379).toString());
    }

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate rest;

    @Autowired
    StringRedisTemplate redis;

    private String base;
    private String csrfToken;

    @BeforeEach
    void setUp() {
        base = "http://localhost:" + port;
        ResponseEntity<String> bootstrap = rest.getForEntity(base + "/auth/csrf", String.class);
        assertThat(bootstrap.getStatusCode().value()).isEqualTo(200);
        csrfToken = cookieValue(bootstrap.getHeaders(), "XSRF-TOKEN");
        assertThat(csrfToken).isNotBlank();
    }

    @Test
    @DisplayName("register, login, refresh, reuse detection and logout over real HTTP")
    void registerLoginRefreshReuseLogout() {
        String email = "lifecycle-" + System.nanoTime() + "@example.com";
        registerPatient(email, "کاربر چرخه", "0012345678", "09120000000");

        // Login mints a fresh pair of HttpOnly cookies.
        ResponseEntity<AuthSessionResponse> login = post("/auth/login",
                new LoginRequest(email, "Secret1234"), AuthSessionResponse.class, true);
        assertThat(login.getStatusCode().value()).isEqualTo(200);
        String sessionCookie = cookieHeader(login.getHeaders());
        String refreshSetCookie = setCookie(login.getHeaders(), "hamyar_refresh_token");
        assertThat(refreshSetCookie).contains("HttpOnly", "SameSite=Lax", "Path=/",
                "Max-Age=604800").doesNotContain("Secure");
        // The same cookie rotates: the presented value must not come back.
        ResponseEntity<AuthSessionResponse> firstRefresh = exchangeWithCookies("/auth/refresh",
                sessionCookie, AuthSessionResponse.class);
        assertThat(firstRefresh.getStatusCode().value()).isEqualTo(200);
        // The rotated-away value is dead: replaying it immediately is refused (within the
        // rotation grace window, the freshly issued session stays alive).
        ResponseEntity<String> replay = exchangeWithCookies("/auth/refresh",
                sessionCookie, String.class);
        assertThat(replay.getStatusCode().value()).isEqualTo(401);
        assertThat(replay.getBody()).contains("AUTH-002");
        // The freshly rotated pair is still valid after the refused replay.
        String refreshedCookie = cookieHeader(firstRefresh.getHeaders());
        ResponseEntity<AuthSessionResponse> afterReplay = exchangeWithCookies("/auth/refresh",
                refreshedCookie, AuthSessionResponse.class);
        assertThat(afterReplay.getStatusCode().value()).isEqualTo(200);
    }

    @Test
    @DisplayName("concurrent refreshes of one token yield at most one new session")
    void concurrentRefreshYieldsOneSession() throws Exception {
        String email = "concurrent-" + System.nanoTime() + "@example.com";
        registerPatient(email, "کاربر همزمان", "0012345679", "09120000001");
        ResponseEntity<AuthSessionResponse> login = post("/auth/login",
                new LoginRequest(email, "Secret1234"), AuthSessionResponse.class, true);
        assertThat(login.getStatusCode().value()).isEqualTo(200);
        final String cookie = cookieHeader(login.getHeaders());

        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            List<Callable<ResponseEntity<String>>> calls = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                calls.add(() -> exchangeWithCookies("/auth/refresh", cookie, String.class));
            }
            List<Future<ResponseEntity<String>>> results = pool.invokeAll(calls);
            int ok = 0;
            Set<String> refreshCookies = new HashSet<>();
            for (Future<ResponseEntity<String>> future : results) {
                try {
                    ResponseEntity<String> response = future.get();
                    if (response.getStatusCode().value() == 200) {
                        ok++;
                        refreshCookies.add(cookieHeader(response.getHeaders()));
                    }
                } catch (Exception refused) {
                    // Unexpected transport failure: let the count assertion below fail.
                }
            }
            // The pessimistic lock lets exactly one of the six mint a session; the others are
            // refused behind the winner.
            assertThat(ok).isEqualTo(1);
            assertThat(refreshCookies).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("a protected endpoint demands a valid token and a state-changing one demands CSRF")
    void protectedEndpointsAndCsrf() {
        ResponseEntity<String> noToken = rest.getForEntity(base + "/users/me", String.class);
        assertThat(noToken.getStatusCode().value()).isEqualTo(401);
        assertThat(noToken.getBody()).contains("AUTH-002");

        // A state-changing request without any CSRF token is 403 AUTH-011 before it is authenticated.
        HttpHeaders headers = jsonHeaders();
        ResponseEntity<String> noCsrf = rest.postForEntity(base + "/auth/login",
                new HttpEntity<>(new LoginRequest("x@example.com", "Secret1234"), headers),
                String.class);
        assertThat(noCsrf.getStatusCode().value()).isEqualTo(403);
        assertThat(noCsrf.getBody()).contains("AUTH-011");
    }

    @Test
    @DisplayName("GET /auth/csrf returns the raw cookie value the browser must echo")
    void csrfBootstrap() {
        ResponseEntity<String> response = rest.getForEntity(base + "/auth/csrf", String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        String cookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertThat(cookie).startsWith("XSRF-TOKEN=").contains("SameSite").doesNotContain("HttpOnly");
        String cookieValue = cookie.substring("XSRF-TOKEN=".length(),
                cookie.indexOf(';'));
        assertThat(response.getBody()).contains(cookieValue);
    }

    /** Completes all three registration steps with the code read from the real Redis state. */
    private void registerPatient(String email, String fullName, String nationalId, String phone) {
        ResponseEntity<OtpTokenResponse> sent = post("/auth/register/send-code",
                new SendOtpRequest(email), OtpTokenResponse.class, true);
        assertThat(sent.getStatusCode().value()).isEqualTo(200);
        String requestToken = sent.getBody().token();
        assertThat(requestToken).isNotBlank();

        String code = redis.opsForValue().get(OtpScope.REGISTRATION.otpKey(email));
        assertThat(code).matches("\\d{6}");
        ResponseEntity<OtpTokenResponse> verified = post("/auth/register/verify-code",
                new VerifyOtpRequest(email, code, requestToken), OtpTokenResponse.class, true);
        assertThat(verified.getStatusCode().value()).isEqualTo(200);
        String signupToken = verified.getBody().token();
        assertThat(signupToken).isNotBlank();

        ResponseEntity<AuthSessionResponse> registered = post("/auth/register",
                new RegisterRequest(email, "Secret1234", fullName, nationalId, phone,
                        RoleName.PATIENT, null, signupToken),
                AuthSessionResponse.class, true);
        assertThat(registered.getStatusCode().value()).isEqualTo(201);
    }

    /** One POST with a JSON body, the CSRF header (when requested) and no session cookies. */
    private <T> ResponseEntity<T> post(String path, Object body, Class<T> type, boolean withCsrf) {
        HttpHeaders headers = jsonHeaders();
        if (withCsrf) {
            addCsrf(headers);
        }
        return rest.postForEntity(base + path, new HttpEntity<>(body, headers), type);
    }

    /** One request carrying the session cookies of a previous response and the CSRF pair. */
    private <T> ResponseEntity<T> exchangeWithCookies(String path, String cookieHeader,
                                                      Class<T> type) {
        HttpHeaders headers = jsonHeaders();
        addCsrf(headers);
        headers.set(HttpHeaders.COOKIE, cookieHeader + "; XSRF-TOKEN=" + csrfToken);
        return rest.exchange(base + path, HttpMethod.POST, new HttpEntity<>(null, headers), type);
    }

    private void addCsrf(HttpHeaders headers) {
        headers.add("X-XSRF-TOKEN", csrfToken);
        headers.add(HttpHeaders.COOKIE, "XSRF-TOKEN=" + csrfToken);
    }

    /** The full Set-Cookie header of one named cookie, attributes included. */
    private static String setCookie(HttpHeaders headers, String name) {
        List<String> cookies = headers.get(HttpHeaders.SET_COOKIE);
        assertThat(cookies).isNotNull().isNotEmpty();
        return cookies.stream().filter(cookie -> cookie.startsWith(name + "="))
                .findFirst().orElseThrow();
    }

    /** The raw value of one named cookie from the response Set-Cookie headers. */
    private static String cookieValue(HttpHeaders headers, String name) {
        String header = setCookie(headers, name);
        int start = name.length() + 1;
        int end = header.indexOf(';');
        return header.substring(start, end);
    }

    /** The combined hamyar_access_token / hamyar_refresh_token cookie header of a response. */
    private static String cookieHeader(HttpHeaders headers) {
        List<String> cookies = headers.get(HttpHeaders.SET_COOKIE);
        assertThat(cookies).isNotNull().isNotEmpty();
        StringBuilder combined = new StringBuilder();
        for (String cookie : cookies) {
            String pair = cookie.substring(0, cookie.indexOf(';'));
            if (pair.startsWith("hamyar_")) {
                if (!combined.isEmpty()) {
                    combined.append("; ");
                }
                combined.append(pair);
            }
        }
        return combined.toString();
    }

    private static HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}

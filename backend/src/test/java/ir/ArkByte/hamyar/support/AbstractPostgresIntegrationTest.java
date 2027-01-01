package ir.ArkByte.hamyar.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Shared base for PostgreSQL integration tests.
 *
 * <p>Starts one {@code postgres:16-alpine} container per test class through Testcontainers and
 * skips the class cleanly when Docker is not available. When {@code HAMYAR_PG_TEST_URL} is set,
 * its connection values take precedence over the container values so an external disposable
 * database can still be used.</p>
 */
@Testcontainers(disabledWithoutDocker = true)
public abstract class AbstractPostgresIntegrationTest {

    @Container
    protected static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))
                    .withDatabaseName("hamyar")
                    .withUsername("hamyar")
                    .withPassword("hamyar");

    protected static String postgresUrl() {
        String env = System.getenv("HAMYAR_PG_TEST_URL");
        if (env != null && !env.isBlank()) {
            return env;
        }
        ensurePostgresStarted();
        return POSTGRES.getJdbcUrl();
    }

    /**
     * Starts the container on demand. With {@code @TestInstance(PER_CLASS)}, JUnit creates the
     * test instance (and Spring loads the context) before {@code BeforeAll} callbacks run, so an
     * eager {@code @DynamicPropertySource} may need the container before the extension starts it.
     */
    private static void ensurePostgresStarted() {
        if (!POSTGRES.isRunning()) {
            POSTGRES.start();
        }
    }

    protected static String postgresUsername() {
        if (useEnvironment()) {
            String env = System.getenv("HAMYAR_PG_TEST_USERNAME");
            return env == null || env.isBlank() ? "postgres" : env;
        }
        return POSTGRES.getUsername();
    }

    protected static String postgresPassword() {
        if (useEnvironment()) {
            String env = System.getenv("HAMYAR_PG_TEST_PASSWORD");
            return env == null ? "" : env;
        }
        return POSTGRES.getPassword();
    }

    protected static void registerPostgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", AbstractPostgresIntegrationTest::postgresUrl);
        registry.add("spring.datasource.username", AbstractPostgresIntegrationTest::postgresUsername);
        registry.add("spring.datasource.password", AbstractPostgresIntegrationTest::postgresPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    private static boolean useEnvironment() {
        String env = System.getenv("HAMYAR_PG_TEST_URL");
        return env != null && !env.isBlank();
    }
}

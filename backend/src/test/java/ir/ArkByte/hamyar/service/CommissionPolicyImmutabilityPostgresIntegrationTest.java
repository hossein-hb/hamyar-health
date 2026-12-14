package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import ir.ArkByte.hamyar.payment.api.dto.CommissionPolicyRequest;
import ir.ArkByte.hamyar.payment.api.dto.CommissionPolicyResponse;
import ir.ArkByte.hamyar.payment.service.CommissionPolicyService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import javax.sql.DataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Verifies commission-policy history protection on real PostgreSQL. */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "hamyar.payment.refund.scheduling-enabled=false"
})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class CommissionPolicyImmutabilityPostgresIntegrationTest {

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username", () -> env("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password", () -> env("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired private CommissionPolicyService policies;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;

    @MockitoBean private PaymentGateway paymentGateway;
    @MockitoBean private OtpService otpService;
    @MockitoBean private AccessTokenStore accessTokenStore;

    private Long adminId;

    @BeforeEach
    void createAdmin() {
        User admin = new User("commission-admin-" + UUID.randomUUID() + "@example.test", "test-hash",
                "Commission Policy Test Admin", nationalId(), roles.findByName(RoleName.ADMIN).orElseThrow());
        admin.setPasswordChangedAt(Instant.now());
        adminId = users.saveAndFlush(admin).getId();
    }

    @Test
    void directRateUpdateIsRejectedAndPersistedRateIsUnchanged() {
        CommissionPolicyResponse policy = createActive("10.00");

        assertMutationRejected(() -> jdbc.update(
                "update commission_policies set rate=? where id=?", new BigDecimal("11.00"), policy.id()));

        assertMoney("10.00", policy.id());
    }

    @Test
    void directVersionUpdateIsRejected() {
        CommissionPolicyResponse policy = createActive("10.00");
        long replacement = policy.version() + 100_000;

        assertMutationRejected(() -> jdbc.update(
                "update commission_policies set version=? where id=?", replacement, policy.id()));

        assertEquals(policy.version(), version(policy.id()));
    }

    @Test
    void creatorAndCreationTimeAreImmutable() {
        CommissionPolicyResponse policy = createActive("10.00");
        Long anotherAdminId = saveAdmin().getId();

        assertMutationRejected(() -> jdbc.update(
                "update commission_policies set created_by=? where id=?", anotherAdminId, policy.id()));
        assertMutationRejected(() -> jdbc.update(
                "update commission_policies set created_at=created_at + interval '1 second' where id=?",
                policy.id()));

        assertEquals(1L, jdbc.queryForObject(
                "select count(*) from commission_policies where id=?", Long.class, policy.id()));
    }

    @Test
    void directDeleteIsRejected() {
        CommissionPolicyResponse policy = createActive("10.00");

        assertMutationRejected(() -> jdbc.update("delete from commission_policies where id=?", policy.id()));

        assertEquals(1L, jdbc.queryForObject(
                "select count(*) from commission_policies where id=?", Long.class, policy.id()));
    }

    @Test
    void immutableTermsCannotBeChangedTogetherWithActiveState() {
        CommissionPolicyResponse policy = createActive("10.00");

        assertMutationRejected(() -> jdbc.update(
                "update commission_policies set rate=?, active=false where id=?",
                new BigDecimal("12.00"), policy.id()));

        assertMoney("10.00", policy.id());
        assertTrue(active(policy.id()));
    }

    @Test
    void currentlyActivePolicyCanBeDeactivated() {
        CommissionPolicyResponse policy = createActive("10.00");

        assertEquals(1, jdbc.update("update commission_policies set active=false where id=?", policy.id()));

        assertTrue(!active(policy.id()));
        assertMoney("10.00", policy.id());
    }

    @Test
    void higherVersionCanBeInsertedAsTheNewActivePolicy() {
        CommissionPolicyResponse old = createActive("10.00");
        jdbc.update("update commission_policies set active=false where id=?", old.id());
        long nextVersion = jdbc.queryForObject("select max(version) + 1 from commission_policies", Long.class);

        Long newId = jdbc.queryForObject(
                "insert into commission_policies(version, rate, active, created_by) "
                        + "values (?, ?, true, ?) returning id",
                Long.class, nextVersion, new BigDecimal("12.50"), adminId);

        assertNotNull(newId);
        assertEquals(nextVersion, version(newId));
        assertTrue(active(newId));
        assertEquals(1L, activeCount());
    }

    @Test
    void existingSingleActivePolicyConstraintStillRejectsAnotherActiveInsert() {
        createActive("10.00");
        long nextVersion = jdbc.queryForObject("select max(version) + 1 from commission_policies", Long.class);

        assertThrows(DataAccessException.class, () -> jdbc.update(
                "insert into commission_policies(version, rate, active, created_by) values (?, ?, true, ?)",
                nextVersion, new BigDecimal("15.00"), adminId));

        assertEquals(1L, activeCount());
    }

    @Test
    void applicationVersionCreationDeactivatesOldAndPreservesItsTerms() {
        CommissionPolicyResponse old = createActive("7.50");

        CommissionPolicyResponse current = policies.createAndActivate(adminId,
                new CommissionPolicyRequest(new BigDecimal("9.25")));

        assertEquals(old.version() + 1, current.version());
        assertTrue(current.active());
        assertTrue(!active(old.id()));
        assertMoney("7.50", old.id());
        assertMoney("9.25", current.id());
        assertEquals(1L, activeCount());
    }

    @Test
    void inactivePolicyCannotBeReactivated() {
        CommissionPolicyResponse old = createActive("10.00");
        jdbc.update("update commission_policies set active=false where id=?", old.id());

        assertMutationRejected(() -> jdbc.update(
                "update commission_policies set active=true where id=?", old.id()));

        assertTrue(!active(old.id()));
    }

    @Test
    void truncateIsRejectedAndNonpositiveVersionsRemainForbidden() {
        createActive("10.00");

        assertTruncateRejected();
        assertThrows(DataAccessException.class, () -> jdbc.update(
                "insert into commission_policies(version, rate, active, created_by) values (?, ?, false, ?)",
                -1L, new BigDecimal("10.00"), adminId));

        assertEquals(1L, activeCount());
    }

    private CommissionPolicyResponse createActive(String rate) {
        return policies.createAndActivate(adminId,
                new CommissionPolicyRequest(new BigDecimal(rate)));
    }

    private User saveAdmin() {
        User admin = new User("commission-admin-" + UUID.randomUUID() + "@example.test", "test-hash",
                "Commission Policy Test Admin", nationalId(), roles.findByName(RoleName.ADMIN).orElseThrow());
        admin.setPasswordChangedAt(Instant.now());
        return users.saveAndFlush(admin);
    }

    private String nationalId() {
        return Long.toString(ThreadLocalRandom.current().nextLong(1_000_000_000L, 10_000_000_000L));
    }

    private void assertMutationRejected(Runnable mutation) {
        DataAccessException exception = assertThrows(DataAccessException.class, mutation::run);
        assertTrue(rootMessage(exception).toLowerCase(Locale.ROOT).contains("commission polic"),
                rootMessage(exception));
    }

    private void assertTruncateRejected() {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            var savepoint = connection.setSavepoint();
            SQLException exception = assertThrows(SQLException.class, () -> {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("truncate table commission_policies cascade");
                }
            });
            assertTrue(exception.getMessage().contains("Commission policy history cannot be truncated"),
                    exception.getMessage());
            connection.rollback(savepoint);
            connection.rollback();
        } catch (SQLException exception) {
            throw new AssertionError("Unable to verify the PostgreSQL TRUNCATE guard", exception);
        }
    }

    private String rootMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return String.valueOf(root.getMessage());
    }

    private void assertMoney(String expected, Long id) {
        assertEquals(new BigDecimal(expected), jdbc.queryForObject(
                "select rate from commission_policies where id=?", BigDecimal.class, id));
    }

    private Long version(Long id) {
        return jdbc.queryForObject("select version from commission_policies where id=?", Long.class, id);
    }

    private boolean active(Long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select active from commission_policies where id=?", Boolean.class, id));
    }

    private long activeCount() {
        return jdbc.queryForObject("select count(*) from commission_policies where active", Long.class);
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}

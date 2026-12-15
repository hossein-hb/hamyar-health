package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.payment.api.dto.DoctorWithdrawalRequest;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorWithdrawalRepository;
import ir.ArkByte.hamyar.payment.service.DoctorWithdrawalService;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.task.scheduling.enabled=false",
        "hamyar.payment.refund.scheduling-enabled=false"
})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class DoctorWithdrawalPostgresIntegrationTest {

    private static final String TEST_CARD = validCard();
    private static final String TEST_IBAN = validIban();

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username", () -> env("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password", () -> env("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private DoctorRepository doctors;
    @Autowired private SpecialtyRepository specialties;
    @Autowired private DoctorFinancialAccountRepository accounts;
    @MockitoSpyBean private DoctorFinancialTransactionRepository transactions;
    @MockitoSpyBean private DoctorWithdrawalRepository withdrawals;
    @Autowired private DoctorWithdrawalService withdrawalService;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;

    @MockitoBean private PaymentGateway paymentGateway;
    @MockitoBean private OtpService otpService;
    @MockitoBean private AccessTokenStore accessTokenStore;

    @Test
    void concurrentWithdrawalsCannotSpendDebtReservedFundsAndSameKeyIsIdempotent() throws Exception {
        Fixture fixture = fixture(new BigDecimal("100.00"), new BigDecimal("20.00"));
        BigDecimal platformBefore = jdbc.queryForObject(
                "select balance from platform_financial_accounts where id=1", BigDecimal.class);
        long walletRowsBefore = jdbc.queryForObject(
                "select count(*) from wallets where user_id=?", Long.class, fixture.userId());
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = executor.submit(() -> withdrawAfterBarrier(fixture.userId(), "withdraw-race-a", start));
            Future<Boolean> second = executor.submit(() -> withdrawAfterBarrier(fixture.userId(), "withdraw-race-b", start));
            boolean firstSucceeded = first.get(20, TimeUnit.SECONDS);
            boolean secondSucceeded = second.get(20, TimeUnit.SECONDS);
            assertEquals(1, (firstSucceeded ? 1 : 0) + (secondSucceeded ? 1 : 0));
        } finally {
            executor.shutdownNow();
        }

        entityManager.clear();
        DoctorFinancialAccount after = accounts.findByDoctorId(fixture.doctorId()).orElseThrow();
        assertEquals(0, new BigDecimal("40.00").compareTo(after.getAvailableBalance()));
        assertEquals(0, new BigDecimal("20.00").compareTo(after.getOutstandingDebt()));
        assertEquals(1L, jdbc.queryForObject("select count(*) from doctor_withdrawals where doctor_id=?",
                Long.class, fixture.doctorId()));
        assertEquals(1L, jdbc.queryForObject("select count(*) from doctor_financial_transactions "
                + "where account_id=? and transaction_type='WITHDRAWAL'", Long.class, after.getId()));
        assertEquals(0, platformBefore.compareTo(jdbc.queryForObject(
                "select balance from platform_financial_accounts where id=1", BigDecimal.class)));
        assertEquals(walletRowsBefore, jdbc.queryForObject(
                "select count(*) from wallets where user_id=?", Long.class, fixture.userId()));

        var persisted = withdrawals.findByDoctorIdAndIdempotencyKey(fixture.doctorId(), "withdraw-race-a")
                .or(() -> withdrawals.findByDoctorIdAndIdempotencyKey(fixture.doctorId(), "withdraw-race-b"))
                .orElseThrow();
        var replay = withdrawalService.create(fixture.userId(), persisted.getIdempotencyKey(),
                new DoctorWithdrawalRequest(new BigDecimal("60.00"), TEST_CARD, TEST_IBAN));
        assertEquals(persisted.getId(), replay.id());
        assertEquals(1L, jdbc.queryForObject("select count(*) from doctor_withdrawals where doctor_id=?",
                Long.class, fixture.doctorId()));
    }

    @Test
    void sameKeyRequiresSamePayloadAndIsScopedPerDoctor() {
        Fixture firstDoctor = fixture(new BigDecimal("200.00"), BigDecimal.ZERO);
        var original = withdrawalService.create(firstDoctor.userId(), "same-key",
                new DoctorWithdrawalRequest(new BigDecimal("20.00"), TEST_CARD, TEST_IBAN));
        var replay = withdrawalService.create(firstDoctor.userId(), "same-key",
                new DoctorWithdrawalRequest(new BigDecimal("20.00"), TEST_CARD, TEST_IBAN));

        assertEquals(original.id(), replay.id());
        assertThrows(ConflictException.class, () -> withdrawalService.create(firstDoctor.userId(), "same-key",
                new DoctorWithdrawalRequest(new BigDecimal("21.00"), TEST_CARD, TEST_IBAN)));
        assertThrows(ConflictException.class, () -> withdrawalService.create(firstDoctor.userId(), "same-key",
                new DoctorWithdrawalRequest(new BigDecimal("20.00"), differentValidCard(), TEST_IBAN)));
        assertThrows(ConflictException.class, () -> withdrawalService.create(firstDoctor.userId(), "same-key",
                new DoctorWithdrawalRequest(new BigDecimal("20.00"), TEST_CARD, differentValidIban())));

        Fixture secondDoctor = fixture(new BigDecimal("200.00"), BigDecimal.ZERO);
        var otherDoctorWithdrawal = withdrawalService.create(secondDoctor.userId(), "same-key",
                new DoctorWithdrawalRequest(new BigDecimal("20.00"), TEST_CARD, TEST_IBAN));
        assertNotEquals(original.id(), otherDoctorWithdrawal.id());
        assertEquals(1L, jdbc.queryForObject("select count(*) from doctor_withdrawals where doctor_id=?",
                Long.class, firstDoctor.doctorId()));
        assertEquals(1L, jdbc.queryForObject("select count(*) from doctor_withdrawals where doctor_id=?",
                Long.class, secondDoctor.doctorId()));
        String fingerprint = jdbc.queryForObject(
                "select request_fingerprint from doctor_withdrawals where id=?", String.class, original.id());
        assertTrue(fingerprint.matches("[0-9a-f]{64}"));
        assertFalse(fingerprint.contains(TEST_CARD));
        assertFalse(fingerprint.contains(TEST_IBAN));
    }

    @Test
    void concurrentSameKeyRequestsCreateOneWithdrawalAndOneDebit() throws Exception {
        Fixture fixture = fixture(new BigDecimal("100.00"), BigDecimal.ZERO);
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Long> first = executor.submit(() -> withdrawSameKeyAfterBarrier(
                    fixture.userId(), "concurrent-same-key", start));
            Future<Long> second = executor.submit(() -> withdrawSameKeyAfterBarrier(
                    fixture.userId(), "concurrent-same-key", start));
            Long firstId = first.get(20, TimeUnit.SECONDS);
            Long secondId = second.get(20, TimeUnit.SECONDS);
            assertEquals(firstId, secondId);
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }

        entityManager.clear();
        DoctorFinancialAccount after = accounts.findByDoctorId(fixture.doctorId()).orElseThrow();
        assertEquals(0, new BigDecimal("80.00").compareTo(after.getAvailableBalance()));
        assertEquals(1L, jdbc.queryForObject("select count(*) from doctor_withdrawals where doctor_id=?",
                Long.class, fixture.doctorId()));
        assertEquals(1L, jdbc.queryForObject("select count(*) from doctor_financial_transactions "
                + "where account_id=? and transaction_type='WITHDRAWAL'", Long.class, after.getId()));
    }

    @Test
    void ledgerInsertFailureRollsBackAccountAndWithdrawalRecord() {
        Fixture fixture = fixture(new BigDecimal("100.00"), new BigDecimal("20.00"));
        doThrow(new IllegalStateException("forced ledger insert failure"))
                .when(transactions).saveAndFlush(any());

        assertThrows(RuntimeException.class, () -> withdrawalService.create(fixture.userId(),
                "ledger-insert-failure", new DoctorWithdrawalRequest(new BigDecimal("50.00"),
                        TEST_CARD, TEST_IBAN)));

        assertUnchanged(fixture);
    }

    @Test
    void withdrawalRecordInsertFailureRollsBackAccountMutation() {
        Fixture fixture = fixture(new BigDecimal("100.00"), new BigDecimal("20.00"));
        doThrow(new IllegalStateException("forced withdrawal insert failure"))
                .when(withdrawals).saveAndFlush(any());

        assertThrows(RuntimeException.class, () -> withdrawalService.create(fixture.userId(),
                "withdrawal-insert-failure", new DoctorWithdrawalRequest(new BigDecimal("50.00"),
                        TEST_CARD, TEST_IBAN)));

        assertUnchanged(fixture);
    }

    @Test
    void outerTransactionRollbackRemovesAccountDebitWithdrawalAndLedgerTogether() {
        Fixture fixture = fixture(new BigDecimal("100.00"), new BigDecimal("20.00"));
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            withdrawalService.create(fixture.userId(), "rollback-withdrawal",
                    new DoctorWithdrawalRequest(new BigDecimal("50.00"), TEST_CARD, TEST_IBAN));
            throw new IllegalStateException("force rollback after withdrawal service returns");
        }));

        entityManager.clear();
        DoctorFinancialAccount account = accounts.findByDoctorId(fixture.doctorId()).orElseThrow();
        assertEquals(0, new BigDecimal("100.00").compareTo(account.getAvailableBalance()));
        assertEquals(0, new BigDecimal("20.00").compareTo(account.getOutstandingDebt()));
        assertEquals(0L, jdbc.queryForObject("select count(*) from doctor_withdrawals where doctor_id=?",
                Long.class, fixture.doctorId()));
        assertEquals(0L, jdbc.queryForObject("select count(*) from doctor_financial_transactions "
                + "where account_id=? and transaction_type='WITHDRAWAL'", Long.class, account.getId()));
    }

    private void assertUnchanged(Fixture fixture) {
        entityManager.clear();
        DoctorFinancialAccount account = accounts.findByDoctorId(fixture.doctorId()).orElseThrow();
        assertEquals(0, new BigDecimal("100.00").compareTo(account.getAvailableBalance()));
        assertEquals(0, new BigDecimal("20.00").compareTo(account.getOutstandingDebt()));
        assertEquals(0L, jdbc.queryForObject("select count(*) from doctor_withdrawals where doctor_id=?",
                Long.class, fixture.doctorId()));
        assertEquals(0L, jdbc.queryForObject("select count(*) from doctor_financial_transactions "
                + "where account_id=? and transaction_type='WITHDRAWAL'", Long.class, account.getId()));
    }

    private Long withdrawSameKeyAfterBarrier(Long userId, String key, CyclicBarrier start) throws Exception {
        start.await(10, TimeUnit.SECONDS);
        return new TransactionTemplate(transactionManager).execute(status -> {
            jdbc.queryForObject("select pg_backend_pid()", Integer.class);
            jdbc.queryForObject("select txid_current()", Long.class);
            return withdrawalService.create(userId, key,
                    new DoctorWithdrawalRequest(new BigDecimal("20.00"), TEST_CARD, TEST_IBAN)).id();
        });
    }

    private boolean withdrawAfterBarrier(Long userId, String key, CyclicBarrier start) throws Exception {
        start.await(10, TimeUnit.SECONDS);
        try {
            withdrawalService.create(userId, key,
                    new DoctorWithdrawalRequest(new BigDecimal("60.00"), TEST_CARD, TEST_IBAN));
            return true;
        } catch (BusinessRuleViolationException insufficient) {
            return false;
        }
    }

    private Fixture fixture(BigDecimal available, BigDecimal debt) {
        String suffix = UUID.randomUUID().toString();
        User user = new User("doctor-withdrawal-" + suffix + "@example.test", "test-hash", "Test Doctor",
                String.format("%010d", Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 10_000_000_000L)),
                roles.findByName(RoleName.DOCTOR).orElseThrow());
        user.setPasswordChangedAt(Instant.now());
        user = users.saveAndFlush(user);
        Specialty specialty = specialties.saveAndFlush(new Specialty("Withdrawal test " + suffix));
        Doctor doctor = new Doctor(user, specialty, "WD-LIC-" + suffix);
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        doctor.setVerifiedAt(Instant.now());
        doctor = doctors.saveAndFlush(doctor);
        DoctorFinancialAccount account = new DoctorFinancialAccount(doctor);
        account.applyBalances(available, debt);
        accounts.saveAndFlush(account);
        return new Fixture(user.getId(), doctor.getId());
    }

    private static String validCard() {
        String prefix = "603799123456789";
        for (int digit = 0; digit <= 9; digit++) {
            String candidate = prefix + digit;
            if (passesLuhn(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to construct test card");
    }

    private static boolean passesLuhn(String digits) {
        int sum = 0;
        boolean doubleDigit = false;
        for (int index = digits.length() - 1; index >= 0; index--) {
            int value = digits.charAt(index) - '0';
            if (doubleDigit) {
                value *= 2;
                if (value > 9) {
                    value -= 9;
                }
            }
            sum += value;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }

    private static String differentValidCard() {
        String prefix = "603799987654321";
        for (int digit = 0; digit <= 9; digit++) {
            String candidate = prefix + digit;
            if (passesLuhn(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to construct test card");
    }

    private static String validIban() {
        return ibanForBody("1234567890123456789012");
    }

    private static String differentValidIban() {
        return ibanForBody("2234567890123456789012");
    }

    private static String ibanForBody(String body) {
        String rearranged = body + "182700";
        int remainder = 0;
        for (int index = 0; index < rearranged.length(); index++) {
            remainder = (remainder * 10 + rearranged.charAt(index) - '0') % 97;
        }
        return "IR" + String.format("%02d", 98 - remainder) + body;
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private record Fixture(Long userId, Long doctorId) { }
}

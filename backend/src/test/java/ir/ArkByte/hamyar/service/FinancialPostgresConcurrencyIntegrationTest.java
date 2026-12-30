package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.CancelAppointmentRequest;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.service.AppointmentExpiryLockService;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.auth.api.dto.DoctorRegisterRequest;
import ir.ArkByte.hamyar.auth.api.dto.RegisterRequest;
import ir.ArkByte.hamyar.auth.otp.OtpScope;
import ir.ArkByte.hamyar.auth.otp.OtpService;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.AuthService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.doctor.service.AvailabilitySlotService;
import ir.ArkByte.hamyar.appointment.service.SessionService;
import ir.ArkByte.hamyar.payment.domain.CancellationActor;
import ir.ArkByte.hamyar.payment.domain.CancellationPolicy;
import ir.ArkByte.hamyar.payment.domain.CancellationPolicyRule;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.api.dto.DoctorWithdrawalRequest;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocationType;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.gateway.MockPaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.PaymentInitResult;
import ir.ArkByte.hamyar.payment.gateway.PaymentVerifyResult;
import ir.ArkByte.hamyar.payment.gateway.RefundResult;
import ir.ArkByte.hamyar.payment.repository.AppointmentCancellationRepository;
import ir.ArkByte.hamyar.payment.repository.CancellationPolicyRepository;
import ir.ArkByte.hamyar.payment.repository.CancellationPolicyRuleRepository;
import ir.ArkByte.hamyar.payment.repository.CommissionPolicyRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentAllocationRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialLedgerService;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialService;

import ir.ArkByte.hamyar.payment.service.DoctorWithdrawalService;
import ir.ArkByte.hamyar.payment.service.PaymentService;
import ir.ArkByte.hamyar.payment.service.RefundClaimService;
import ir.ArkByte.hamyar.payment.service.RefundCompletionService;
import ir.ArkByte.hamyar.payment.service.RefundOutboxWorker;
import ir.ArkByte.hamyar.payment.service.RefundQueryService;
import ir.ArkByte.hamyar.payment.service.RefundRetryPolicy;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserPreferenceRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.wallet.domain.Wallet;
import ir.ArkByte.hamyar.wallet.domain.WalletTransactionType;
import ir.ArkByte.hamyar.wallet.repository.WalletRepository;
import ir.ArkByte.hamyar.wallet.repository.WalletTransactionRepository;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** PostgreSQL-only financial tests. Each racing worker owns a committed, independent transaction. */
@SpringBootTest(webEnvironment = WebEnvironment.MOCK, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.task.scheduling.enabled=false",
        "hamyar.payment.refund.scheduling-enabled=false"
})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class FinancialPostgresConcurrencyIntegrationTest {

    private static final BigDecimal PRICE = new BigDecimal("500000.00");
    private static final BigDecimal WALLET_SEED = new BigDecimal("1000000.00");
    private static final BigDecimal COMMISSION_RATE = new BigDecimal("12.00");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username", () -> env("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password", () -> env("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private UserPreferenceRepository preferences;
    @Autowired private DoctorRepository doctors;
    @Autowired private SpecialtyRepository specialties;
    @Autowired private AvailabilitySlotRepository slots;
    @Autowired private ir.ArkByte.hamyar.appointment.repository.AppointmentRepository appointments;
    @Autowired private WalletRepository wallets;
    @Autowired private WalletTransactionRepository walletTransactions;
    @Autowired private PaymentRepository payments;
    @Autowired private PaymentAllocationRepository allocations;
    @Autowired private DoctorFinancialAccountRepository doctorAccounts;
    @Autowired private DoctorFinancialTransactionRepository doctorTransactions;
    @Autowired private PlatformFinancialAccountRepository platformAccounts;
    @Autowired private PlatformFinancialTransactionRepository platformTransactions;
    @Autowired private RefundTransactionRepository refunds;
    @Autowired private AppointmentCancellationRepository cancellations;
    @Autowired private CommissionPolicyRepository commissionPolicies;
    @Autowired private CancellationPolicyRepository cancellationPolicies;
    @Autowired private CancellationPolicyRuleRepository cancellationRules;
    @Autowired private PaymentService paymentService;
    @Autowired private WalletService walletService;
    @Autowired private CancellationFinancialService cancellationFinancialService;
    @Autowired private CancellationFinancialLedgerService cancellationFinancialLedgerService;
    @Autowired private DoctorWithdrawalService doctorWithdrawalService;
    @Autowired private RefundClaimService refundClaimService;
    @Autowired private RefundCompletionService refundCompletionService;
    @Autowired private RefundOutboxWorker refundOutboxWorker;
    @Autowired private RefundQueryService refundQueryService;
    @Autowired private AppointmentService appointmentService;
    @Autowired private AppointmentExpiryLockService appointmentExpiryLockService;
    @Autowired private SessionService sessionService;
    @Autowired private AvailabilitySlotService availabilitySlotService;
    @Autowired private AuthService authService;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;
    @Autowired private DataSource dataSource;

    @MockitoBean private PaymentGateway paymentGateway;
    @MockitoBean private OtpService otpService;
    @MockitoBean private AccessTokenStore accessTokenStore;

    @BeforeEach
    void allowTestRegistrationTokens() {
        doNothing().when(otpService).requireToken(anyString(), anyString(), eq(OtpScope.REGISTRATION));
        doNothing().when(otpService).consumeToken(anyString(), anyString(), eq(OtpScope.REGISTRATION));
    }

    @Test
    @DisplayName("admin cannot approve a top-up and verified mock callback credits it exactly once")
    void adminManualTopUpApprovalIsRejectedAndGatewayCallbackCreditsOnce() {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO);
        MockPaymentGateway localMockGateway = new MockPaymentGateway("http://localhost:18080");
        when(paymentGateway.gatewayName()).thenReturn("MOCK");
        when(paymentGateway.initiate(any(Payment.class)))
                .thenAnswer(invocation -> localMockGateway.initiate(invocation.getArgument(0)));
        when(paymentGateway.verify(any(Payment.class), anyMap()))
                .thenAnswer(invocation -> localMockGateway.verify(
                        invocation.getArgument(0), invocation.getArgument(1)));

        var initiated = paymentService.initiate(fixture.patient().getId(),
                new BigDecimal("120000.00"), "Integration top-up");
        Payment pending = payments.findById(initiated.paymentId()).orElseThrow();
        assertEquals(PaymentStatus.PENDING, pending.getStatus());
        String authority = pending.getAuthority();

        assertThrows(ConflictException.class,
                () -> paymentService.approveManually(initiated.paymentId(), fixture.admin().getId()));
        assertEquals("PENDING", scalarString("select status from payments where id=?", initiated.paymentId()));
        assertMoney("0.00", scalarMoney("select captured_amount from payments where id=?", initiated.paymentId()));
        assertMoney("0.00", walletBalance(fixture));
        assertEquals(0L, scalar("select count(*) from wallet_transactions where wallet_id=?",
                fixture.wallet().getId()));

        Map<String, String> callback = Map.of("authority", authority, "success", "true");
        assertTrue(paymentService.processCallback(initiated.paymentId(), callback).accepted());
        assertTrue(paymentService.processCallback(initiated.paymentId(), callback).accepted());

        assertEquals("APPROVED", scalarString("select status from payments where id=?", initiated.paymentId()));
        assertMoney("120000.00", scalarMoney("select captured_amount from payments where id=?", initiated.paymentId()));
        assertMoney("120000.00", walletBalance(fixture));
        assertEquals(1L, scalar("select count(*) from wallet_transactions where wallet_id=? "
                + "and type='CREDIT' and reference_type='PAYMENT' and reference_id=?",
                fixture.wallet().getId(), initiated.paymentId()));
        assertMoney("120000.00", scalarMoney("select coalesce(sum(amount),0) from wallet_transactions "
                + "where wallet_id=? and type='CREDIT' and reference_type='PAYMENT' and reference_id=?",
                fixture.wallet().getId(), initiated.paymentId()));
    }

    @Test
    @DisplayName("wallet payment requires a verified doctor with an active account, not booking availability")
    void walletPaymentChecksVerifiedActiveDoctorAndIgnoresAcceptingBookings() {
        Fixture acceptingDisabled = fixture(PRICE, WALLET_SEED);
        jdbc.update("update doctors set is_accepting_bookings=false where id=?",
                acceptingDisabled.doctor().getId());

        paymentService.payAppointmentFromWallet(acceptingDisabled.patient().getId(),
                acceptingDisabled.appointment().getId());
        assertEquals("APPROVED", scalarString("select status from payments where appointment_id=?",
                acceptingDisabled.appointment().getId()));
        assertMoney("500000.00", walletBalance(acceptingDisabled));
        assertEquals(2L, scalar("select count(*) from payment_allocations where appointment_id=?",
                acceptingDisabled.appointment().getId()));

        Fixture inactive = fixture(PRICE, WALLET_SEED);
        jdbc.update("update users set is_active=false where id=?", inactive.doctor().getUser().getId());
        assertThrows(ForbiddenOperationException.class, () -> paymentService.payAppointmentFromWallet(
                inactive.patient().getId(), inactive.appointment().getId()));
        assertNoCapturedFinancialEffects(inactive);

        Fixture unverified = fixture(PRICE, WALLET_SEED);
        jdbc.update("update doctors set verification_status='PENDING', verified_at=null, rejection_reason=null "
                        + "where id=?", unverified.doctor().getId());
        assertThrows(ForbiddenOperationException.class, () -> paymentService.payAppointmentFromWallet(
                unverified.patient().getId(), unverified.appointment().getId()));
        assertNoCapturedFinancialEffects(unverified);
    }

    @Test
    @DisplayName("gateway capture revalidates doctor verification and active account state")
    void gatewayCallbackRejectsIneligibleDoctorWithoutCaptureOrAllocation() {
        Fixture inactive = fixture(PRICE, BigDecimal.ZERO);
        var inactivePayment = initiateGatewayAppointment(inactive);
        jdbc.update("update users set is_active=false where id=?", inactive.doctor().getUser().getId());
        when(paymentGateway.verify(any(Payment.class), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "INACTIVE-CAPTURE", "verified"));
        assertThrows(ForbiddenOperationException.class, () -> paymentService.processCallback(
                inactivePayment.paymentId(), Map.of("authority", inactivePayment.authority(), "success", "true")));
        assertNoCapturedFinancialEffects(inactive);

        Fixture unverified = fixture(PRICE, BigDecimal.ZERO);
        var unverifiedPayment = initiateGatewayAppointment(unverified);
        jdbc.update("update doctors set verification_status='PENDING', verified_at=null, rejection_reason=null "
                        + "where id=?", unverified.doctor().getId());
        when(paymentGateway.verify(any(Payment.class), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "UNVERIFIED-CAPTURE", "verified"));
        assertThrows(ForbiddenOperationException.class, () -> paymentService.processCallback(
                unverifiedPayment.paymentId(), Map.of("authority", unverifiedPayment.authority(), "success", "true")));
        assertNoCapturedFinancialEffects(unverified);
    }

    @Test
    @DisplayName("doctor account deactivation serializes with payment capture")
    void doctorDeactivationWaitsForEligibilityCheckedCapture() throws Exception {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        AtomicInteger paymentPid = new AtomicInteger(-1);
        AtomicInteger deactivationPid = new AtomicInteger(-1);
        CountDownLatch paymentStarted = new CountDownLatch(1);
        CountDownLatch deactivationStarted = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Future<?> payment = null;
        Future<?> deactivation = null;

        try (Connection accountBlocker = dataSource.getConnection()) {
            accountBlocker.setAutoCommit(false);
            lockNowait(accountBlocker, "select id from doctor_financial_accounts where doctor_id=? for update",
                    fixture.doctor().getId());

            payment = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                paymentPid.set(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                paymentStarted.countDown();
                paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());
            }));
            assertTrue(paymentStarted.await(20, TimeUnit.SECONDS));
            awaitBlockedOnQuery(paymentPid.get(), "doctor_financial_accounts");

            deactivation = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                deactivationPid.set(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                deactivationStarted.countDown();
                jdbc.update("update users set is_active=false where id=?", fixture.doctor().getUser().getId());
            }));
            assertTrue(deactivationStarted.await(20, TimeUnit.SECONDS));
            awaitBlockedOnQuery(deactivationPid.get(), "update users");
            assertFalse(payment.isDone());
            assertFalse(deactivation.isDone());

            accountBlocker.rollback();
            payment.get(45, TimeUnit.SECONDS);
            deactivation.get(45, TimeUnit.SECONDS);
        } finally {
            if (payment != null && !payment.isDone()) {
                payment.cancel(true);
            }
            if (deactivation != null && !deactivation.isDone()) {
                deactivation.cancel(true);
            }
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS),
                    "eligibility serialization workers did not terminate");
        }

        assertEquals("APPROVED", scalarString("select status from payments where appointment_id=?",
                fixture.appointment().getId()));
        assertMoney("500000.00", walletBalance(fixture));
        assertEquals(2L, scalar("select count(*) from payment_allocations where appointment_id=?",
                fixture.appointment().getId()));
        assertFalse(jdbc.queryForObject("select is_active from users where id=?", Boolean.class,
                fixture.doctor().getUser().getId()));
        assertTrue(paymentPid.get() != deactivationPid.get(),
                "capture and account deactivation must use separate PostgreSQL connections");
    }

    @Test
    @DisplayName("concurrent duplicate appointment callbacks capture and allocate once")
    void concurrentDuplicateGatewayCallbacksCaptureOnce() throws Exception {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO, COMMISSION_RATE);
        var initiated = initiateGatewayAppointment(fixture);
        jdbc.update("update doctors set is_accepting_bookings=false where id=?", fixture.doctor().getId());
        CyclicBarrier verifiedTogether = new CyclicBarrier(2);
        when(paymentGateway.verify(any(Payment.class), anyMap())).thenAnswer(invocation -> {
            await(verifiedTogether);
            return new PaymentVerifyResult(true, true, "CONCURRENT-CAPTURE", "verified");
        });
        Map<String, String> callback = Map.of("authority", initiated.authority(), "success", "true");

        RaceResult race = race(() -> assertTrue(paymentService.processCallback(
                initiated.paymentId(), callback).accepted()));

        assertIndependentTransactions(race);
        assertTrue(race.outcomes().stream().allMatch(Outcome::succeeded), race.outcomes().toString());
        assertAppointmentPaymentCapturedOnce(fixture, initiated.paymentId(), Set.of("CONCURRENT-CAPTURE"));
    }

    @Test
    @DisplayName("conflicting concurrent successful callback payloads cannot overwrite capture")
    void conflictingConcurrentCallbacksDoNotOverwriteCapturedResult() throws Exception {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO, COMMISSION_RATE);
        var initiated = initiateGatewayAppointment(fixture);
        CyclicBarrier verifiedTogether = new CyclicBarrier(2);
        when(paymentGateway.verify(any(Payment.class), anyMap())).thenAnswer(invocation -> {
            Map<String, String> params = invocation.getArgument(1);
            String reference = params.get("gatewayReference");
            await(verifiedTogether);
            return new PaymentVerifyResult(true, true, reference, "verified");
        });
        List<String> refs = List.of("CONFLICT-CAPTURE-A", "CONFLICT-CAPTURE-B");
        AtomicInteger payloadIndex = new AtomicInteger();

        RaceResult race = race(() -> {
            String reference = refs.get(payloadIndex.getAndIncrement());
            Map<String, String> payload = Map.of("authority", initiated.authority(), "success", "true",
                    "gatewayReference", reference);
            assertTrue(paymentService.processCallback(initiated.paymentId(), payload).accepted());
        });

        assertIndependentTransactions(race);
        assertTrue(race.outcomes().stream().allMatch(Outcome::succeeded), race.outcomes().toString());
        assertAppointmentPaymentCapturedOnce(fixture, initiated.paymentId(), Set.copyOf(refs));
    }

    @Test
    @DisplayName("a late success from a prior attempt cannot capture after a newer attempt wins")
    void successfulCallbacksFromDistinctAttemptsCaptureOnlyOnce() {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO, COMMISSION_RATE);
        var firstAttempt = initiateGatewayAppointment(fixture);
        paymentService.expirePending(firstAttempt.paymentId());
        var secondAttempt = initiateGatewayAppointment(fixture);
        when(paymentGateway.verify(any(Payment.class), anyMap())).thenAnswer(invocation -> {
            Map<String, String> params = invocation.getArgument(1);
            return new PaymentVerifyResult(true, true, "CAPTURE-" + params.get("authority"), "verified");
        });

        var firstResult = paymentService.processCallback(firstAttempt.paymentId(),
                Map.of("authority", firstAttempt.authority(), "success", "true"));
        var losingResult = paymentService.processCallback(secondAttempt.paymentId(),
                Map.of("authority", secondAttempt.authority(), "success", "true"));

        assertTrue(firstResult.accepted());
        assertFalse(losingResult.accepted());
        assertEquals("Payment is no longer payable.", losingResult.message());
        assertEquals("APPROVED", scalarString("select status from payments where id=?",
                firstAttempt.paymentId()));
        assertEquals("PENDING", scalarString("select status from payments where id=?",
                secondAttempt.paymentId()));
        BigDecimal gross = fixture.appointment().getPriceAmount();
        BigDecimal commission = fixture.appointment().getCommissionAmount();
        assertMoney(gross.toPlainString(), scalarMoney("select captured_amount from payments where id=?",
                firstAttempt.paymentId()));
        assertMoney("0.00", scalarMoney("select captured_amount from payments where id=?",
                secondAttempt.paymentId()));
        assertEquals(2L, scalar("select count(*) from payment_allocations where appointment_id=?",
                fixture.appointment().getId()));
        assertEquals(0L, scalar("select count(*) from payment_allocations where payment_id=?",
                secondAttempt.paymentId()));
        assertMoney(gross.toPlainString(), scalarMoney("select sum(amount) from payment_allocations "
                + "where appointment_id=?", fixture.appointment().getId()));
        assertMoney(fixture.appointment().getDoctorNetAmount().toPlainString(), doctorBalance(fixture));
        assertMoney(fixture.platformOpeningBalance().add(commission).toPlainString(),
                platformBalance());
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? "
                + "and transaction_type='APPOINTMENT_EARNING'", fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where appointment_id=? "
                + "and transaction_type='APPOINTMENT_COMMISSION'", fixture.appointment().getId()));
    }

    @Test
    @DisplayName("concurrent callbacks for distinct attempts allow only one capture")
    void concurrentDistinctGatewayCallbacksCaptureOnlyOnce() throws Exception {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO, COMMISSION_RATE);
        var firstAttempt = initiateGatewayAppointment(fixture);
        paymentService.expirePending(firstAttempt.paymentId());
        var secondAttempt = initiateGatewayAppointment(fixture);
        List<InitiatedAppointmentPayment> attempts = List.of(firstAttempt, secondAttempt);
        CyclicBarrier verifiedTogether = new CyclicBarrier(2);
        when(paymentGateway.verify(any(Payment.class), anyMap())).thenAnswer(invocation -> {
            Map<String, String> params = invocation.getArgument(1);
            await(verifiedTogether);
            return new PaymentVerifyResult(true, true, "CAPTURE-" + params.get("authority"), "verified");
        });
        AtomicInteger attemptIndex = new AtomicInteger();
        ConcurrentLinkedQueue<Boolean> accepted = new ConcurrentLinkedQueue<>();

        RaceResult race = race(() -> {
            InitiatedAppointmentPayment attempt = attempts.get(attemptIndex.getAndIncrement());
            accepted.add(paymentService.processCallback(attempt.paymentId(), Map.of(
                    "authority", attempt.authority(), "success", "true")).accepted());
        });

        assertIndependentTransactions(race);
        assertTrue(race.outcomes().stream().allMatch(Outcome::succeeded), race.outcomes().toString());
        assertEquals(2, accepted.size());
        assertEquals(1L, accepted.stream().filter(Boolean::booleanValue).count());
        assertEquals(1L, scalar("select count(*) from payments where appointment_id=? "
                + "and purpose='APPOINTMENT' and captured_amount > 0", fixture.appointment().getId()));
        Long winnerId = scalar("select id from payments where appointment_id=? and captured_amount > 0",
                fixture.appointment().getId());
        assertEquals(2L, scalar("select count(*) from payment_allocations where payment_id=?", winnerId));
        assertEquals(0L, scalar("select count(*) from payment_allocations where appointment_id=? "
                + "and payment_id <> ?", fixture.appointment().getId(), winnerId));
        BigDecimal gross = fixture.appointment().getPriceAmount();
        BigDecimal commission = fixture.appointment().getCommissionAmount();
        assertMoney(gross.toPlainString(), scalarMoney("select sum(captured_amount) from payments "
                + "where appointment_id=?", fixture.appointment().getId()));
        assertMoney(gross.toPlainString(), scalarMoney("select sum(amount) from payment_allocations "
                + "where appointment_id=?", fixture.appointment().getId()));
        assertMoney(fixture.appointment().getDoctorNetAmount().toPlainString(), doctorBalance(fixture));
        assertMoney(fixture.platformOpeningBalance().add(commission).toPlainString(),
                platformBalance());
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? "
                + "and transaction_type='APPOINTMENT_EARNING'", fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where appointment_id=? "
                + "and transaction_type='APPOINTMENT_COMMISSION'", fixture.appointment().getId()));
    }

    @Test
    @DisplayName("wallet payment after the deadline persists EXPIRED and leaves wallet and ledgers untouched")
    void walletPaymentAfterDeadlinePersistsExpiredWithoutDebit() {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        Long appointmentId = fixture.appointment().getId();
        markPendingPayment(appointmentId, Instant.now().minusSeconds(1));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> paymentService.payAppointmentFromWallet(fixture.patient().getId(), appointmentId));

        assertEquals("BIZ-004", exception.getCode());
        assertEquals("مهلت پرداخت این نوبت تمام شده است", exception.getMessage());
        assertEquals("EXPIRED", scalarString("select status from appointments where id=?", appointmentId));
        assertMoney(WALLET_SEED.toPlainString(), walletBalance(fixture));
        assertEquals(0L, scalar("select count(*) from payments where appointment_id=?", appointmentId));
        assertEquals(0L, scalar("select count(*) from payment_allocations where appointment_id=?", appointmentId));
        assertEquals(0L, scalar("select count(*) from doctor_financial_transactions where appointment_id=?", appointmentId));
        assertEquals(0L, scalar("select count(*) from platform_financial_transactions where appointment_id=?", appointmentId));
    }

    @Test
    @DisplayName("late successful callback after expiry queues a full simulated refund without allocations")
    void lateSuccessfulCallbackAfterExpiryIsFullyRefundedWithoutAllocations() {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO);
        markPendingPayment(fixture.appointment().getId(), Instant.now().plusSeconds(900));
        var initiated = initiateGatewayAppointment(fixture);
        jdbc.update("update appointments set payment_expires_at=? where id=?",
                Timestamp.from(Instant.now().minusSeconds(1)), fixture.appointment().getId());
        String gatewayReference = "LATE-EXPIRY-CAPTURE-" + UUID.randomUUID();
        when(paymentGateway.verify(any(Payment.class), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, gatewayReference, "verified"));
        Map<String, String> callback = Map.of("authority", initiated.authority(), "success", "true");

        var firstResult = paymentService.processCallback(initiated.paymentId(), callback);
        var duplicateResult = paymentService.processCallback(initiated.paymentId(), callback);

        assertTrue(firstResult.accepted());
        assertTrue(duplicateResult.accepted());
        assertEquals("EXPIRED", scalarString("select status from appointments where id=?",
                fixture.appointment().getId()));
        assertEquals("APPROVED", scalarString("select status from payments where id=?", initiated.paymentId()));
        assertMoney(PRICE.toPlainString(), scalarMoney("select captured_amount from payments where id=?",
                initiated.paymentId()));
        assertMoney("0.00", scalarMoney("select amount_refunded from payments where id=?",
                initiated.paymentId()));
        assertMoney(PRICE.toPlainString(), scalarMoney("select refund_reserved_amount from payments where id=?",
                initiated.paymentId()));
        assertEquals(1L, scalar("select count(*) from refund_transactions where payment_id=? "
                + "and amount=? and status='PENDING' and execution_mode='SIMULATED'",
                initiated.paymentId(), PRICE));
        assertEquals(1L, scalar("select count(*) from appointment_cancellations where appointment_id=? "
                + "and actor_type='SYSTEM'", fixture.appointment().getId()));
        assertEquals(0L, scalar("select count(*) from payment_allocations where appointment_id=?",
                fixture.appointment().getId()));
        assertEquals(0L, scalar("select count(*) from doctor_financial_transactions where appointment_id=?",
                fixture.appointment().getId()));
        assertEquals(0L, scalar("select count(*) from platform_financial_transactions where appointment_id=?",
                fixture.appointment().getId()));
        jdbc.update("update refund_transactions set status='SUCCEEDED', completed_at=now() "
                + "where payment_id=?", initiated.paymentId());
    }

    @Test
    @DisplayName("late successful callback for cancelled appointment still queues full refund only")
    void lateSuccessfulCallbackAfterCancellationIsFullyRefundedWithoutAllocations() {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO);
        var initiated = initiateGatewayAppointment(fixture);
        appointmentService.cancelByAdmin(fixture.admin().getId(), fixture.appointment().getId(),
                "late callback integration test");
        String gatewayReference = "LATE-CAPTURE-" + UUID.randomUUID();
        when(paymentGateway.verify(any(Payment.class), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, gatewayReference, "verified"));
        Map<String, String> callback = Map.of("authority", initiated.authority(), "success", "true");

        var firstResult = paymentService.processCallback(initiated.paymentId(), callback);
        var duplicateResult = paymentService.processCallback(initiated.paymentId(), callback);

        assertTrue(firstResult.accepted());
        assertTrue(duplicateResult.accepted());
        assertEquals("CANCELLED", scalarString("select status from appointments where id=?",
                fixture.appointment().getId()));
        assertEquals("APPROVED", scalarString("select status from payments where id=?", initiated.paymentId()));
        assertMoney(PRICE.toPlainString(), scalarMoney("select captured_amount from payments where id=?",
                initiated.paymentId()));
        assertMoney("0.00", scalarMoney("select amount_refunded from payments where id=?",
                initiated.paymentId()));
        assertMoney(PRICE.toPlainString(), scalarMoney("select refund_reserved_amount from payments where id=?",
                initiated.paymentId()));
        assertEquals(1L, scalar("select count(*) from refund_transactions where payment_id=? "
                + "and amount=? and status='PENDING' and execution_mode='SIMULATED'",
                initiated.paymentId(), PRICE));
        assertEquals(0L, scalar("select count(*) from payment_allocations where appointment_id=?",
                fixture.appointment().getId()));
        assertEquals(0L, scalar("select count(*) from doctor_financial_transactions where appointment_id=?",
                fixture.appointment().getId()));
        assertEquals(0L, scalar("select count(*) from platform_financial_transactions where appointment_id=?",
                fixture.appointment().getId()));
        assertMoney("0.00", doctorBalance(fixture));
        assertMoney(fixture.platformOpeningBalance().toPlainString(), platformBalance());
    }

    @Test
    @DisplayName("allocation failure after doctor allocation rolls back the complete gateway capture")
    void allocationFailureRollsBackCaptureAndAllFinancialWrites() {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO, COMMISSION_RATE);
        var initiated = initiateGatewayAppointment(fixture);
        when(paymentGateway.verify(any(Payment.class), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "ROLLBACK-CAPTURE", "verified"));
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String function = "test_fail_platform_tx_" + suffix;
        String trigger = "test_fail_platform_tx_insert_" + suffix;
        jdbc.execute("CREATE FUNCTION " + function + "() RETURNS trigger LANGUAGE plpgsql AS $$ "
                + "BEGIN IF NEW.payment_id = " + initiated.paymentId() + " THEN "
                + "RAISE EXCEPTION 'injected platform financial write failure'; END IF; RETURN NEW; END; $$");
        jdbc.execute("CREATE TRIGGER " + trigger + " BEFORE INSERT ON platform_financial_transactions "
                + "FOR EACH ROW EXECUTE FUNCTION " + function + "()");

        try {
            assertThrows(RuntimeException.class, () -> paymentService.processCallback(initiated.paymentId(),
                    Map.of("authority", initiated.authority(), "success", "true")));
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS " + trigger + " ON platform_financial_transactions");
            jdbc.execute("DROP FUNCTION IF EXISTS " + function + "()");
        }

        assertNoCapturedFinancialEffects(fixture);
        assertMoney("0.00", walletBalance(fixture));
        assertEquals(0L, scalar("select count(*) from wallet_transactions where wallet_id=?",
                fixture.wallet().getId()));
    }

    @Test
    @DisplayName("wallet refund rows cannot be claimed or completed through the gateway path")
    void walletRefundOutboxAndCompletionRejectGatewayExecution() {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());
        ensureCancellationPolicy(fixture.admin());
        cancelAsPatient(fixture);
        Long refundId = scalar("select id from refund_transactions where payment_id=?", paymentId(fixture));

        jdbc.update("update refund_transactions set status='PENDING', next_attempt_at=now() - interval '1 second' where id=?",
                refundId);
        Instant now = Instant.now();
        assertFalse(refunds.findDueIds(now, now.minusSeconds(300), 25).contains(refundId));
        assertEquals(0, refundOutboxWorker.processDueRefunds());
        verify(paymentGateway, never()).refund(any(), any(), anyString());

        jdbc.update("update refund_transactions set status='FAILED', next_attempt_at=now() - interval '1 second' where id=?",
                refundId);
        assertFalse(refunds.findDueIds(Instant.now(), Instant.now().minusSeconds(300), 25).contains(refundId));
        assertEquals(0, refundOutboxWorker.processDueRefunds());
        verify(paymentGateway, never()).refund(any(), any(), anyString());

        UUID token = UUID.randomUUID();
        jdbc.update("update refund_transactions set status='PROCESSING', claim_token=?, claimed_at=now() where id=?",
                token, refundId);
        assertThrows(IllegalStateException.class, () -> refundCompletionService.complete(refundId, token,
                new RefundResult(true, "SHOULD_NOT_COMPLETE", null, "invalid wallet gateway completion", true),
                Instant.now()));
        assertEquals("PROCESSING", scalarString("select status from refund_transactions where id=?", refundId));
        assertEquals(1L, scalar("select count(*) from wallet_transactions where wallet_id=? "
                + "and reference_type='APPOINTMENT_REFUND' and type='CREDIT'", fixture.wallet().getId()));
        jdbc.update("update refund_transactions set status='SUCCEEDED', claimed_at=null, claim_token=null where id=?",
                refundId);
    }

    @Test
    @DisplayName("simulated gateway refund is claimed and completed through the worker")
    void simulatedRefundIsClaimedAndProcessed() {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO);
        Long refundId = createGatewayFundedRefund(fixture);
        when(paymentGateway.refund(any(), any(), anyString()))
                .thenReturn(new RefundResult(true, "MOCK-REFUND-INTEGRATION", null,
                        "Simulated refund confirmed.", true));

        assertEquals(1, refundOutboxWorker.processDueRefunds());

        assertEquals("SUCCEEDED", scalarString("select status from refund_transactions where id=?", refundId));
        assertEquals("SIMULATED", scalarString("select execution_mode from refund_transactions where id=?", refundId));
        assertEquals(1L, scalar("select attempt_count from refund_transactions where id=?", refundId));
        assertMoney("450000.00", scalarMoney("select amount_refunded from payments where appointment_id=?",
                fixture.appointment().getId()));
        assertMoney("0.00", walletBalance(fixture));
        assertEquals(0L, scalar("select count(*) from wallet_transactions where wallet_id=? "
                + "and reference_type='APPOINTMENT_REFUND'", fixture.wallet().getId()));
        verify(paymentGateway).refund(any(), any(), anyString());
    }

    @Test
    @DisplayName("refund retry attempts use bounded backoff and terminal exhaustion")
    void simulatedRefundUsesFourBackoffsThenBecomesExhausted() {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO);
        Long refundId = createGatewayFundedRefund(fixture);
        int[] backoffSeconds = {30, 120, 600, 1800};
        Instant attemptTime = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).plusSeconds(5);
        UUID fifthAttemptToken = null;

        for (int attempt = 1; attempt <= RefundRetryPolicy.MAX_ATTEMPTS; attempt++) {
            var claim = refundClaimService.claim(refundId, attemptTime);
            assertNotNull(claim, "attempt " + attempt + " should be claimable");
            assertEquals(attempt, claim.attemptCount());
            if (attempt == RefundRetryPolicy.MAX_ATTEMPTS) {
                fifthAttemptToken = claim.claimToken();
            }
            refundCompletionService.complete(refundId, claim.claimToken(),
                    new RefundResult(false, null, "TEMPORARY_FAILURE", "Simulated failure " + attempt, true),
                    attemptTime);

            assertEquals(attempt, scalar("select attempt_count from refund_transactions where id=?", refundId));
            if (attempt < RefundRetryPolicy.MAX_ATTEMPTS) {
                assertEquals("FAILED", scalarString("select status from refund_transactions where id=?", refundId));
                Long secondsUntilRetry = jdbc.queryForObject(
                        "select cast(extract(epoch from next_attempt_at - to_timestamp(?)) as bigint) "
                                + "from refund_transactions where id=?",
                        Long.class, attemptTime.getEpochSecond(), refundId);
                assertEquals((long) backoffSeconds[attempt - 1], secondsUntilRetry);
                attemptTime = attemptTime.plusSeconds(backoffSeconds[attempt - 1] + 1L);
            } else {
                assertEquals("EXHAUSTED", scalarString("select status from refund_transactions where id=?", refundId));
                assertEquals("TEMPORARY_FAILURE", scalarString(
                        "select failure_code from refund_transactions where id=?", refundId));
                assertEquals("Simulated failure 5", scalarString(
                        "select failure_message from refund_transactions where id=?", refundId));
                assertNotNull(scalar("select extract(epoch from completed_at)::bigint from refund_transactions where id=?",
                        refundId));
            }
        }

        assertFalse(refunds.findDueIds(attemptTime.plusSeconds(3600),
                attemptTime.plusSeconds(3600).minusSeconds(300), 25).contains(refundId));
        assertNull(refundClaimService.claim(refundId, attemptTime.plusSeconds(3600)));
        refundCompletionService.complete(refundId, fifthAttemptToken,
                new RefundResult(true, "STALE_SUCCESS", null, "late stale result", true),
                attemptTime.plusSeconds(3600));
        assertEquals("EXHAUSTED", scalarString("select status from refund_transactions where id=?", refundId));
        assertEquals(5L, scalar("select attempt_count from refund_transactions where id=?", refundId));
        assertEquals("TEMPORARY_FAILURE", scalarString(
                "select failure_code from refund_transactions where id=?", refundId));
        assertMoney("0.00", scalarMoney("select amount_refunded from payments where appointment_id=?",
                fixture.appointment().getId()));
    }

    @Test
    @DisplayName("PostgreSQL stale worker cannot overwrite a reclaimed refund")
    void staleWorkerCannotOverwriteNewClaimAfterLeaseTakeover() {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO);
        Long refundId = createGatewayFundedRefund(fixture);
        Instant firstClaimAt = Instant.now().plusSeconds(5);
        AtomicLong firstTransactionId = new AtomicLong();
        var firstClaim = new TransactionTemplate(transactionManager).execute(status -> {
            firstTransactionId.set(jdbc.queryForObject("select txid_current()", Long.class));
            return refundClaimService.claim(refundId, firstClaimAt);
        });
        assertNotNull(firstClaim);
        UUID tokenA = firstClaim.claimToken();

        Instant takeoverAt = firstClaimAt.plusSeconds(301);
        AtomicLong secondTransactionId = new AtomicLong();
        var secondClaim = new TransactionTemplate(transactionManager).execute(status -> {
            secondTransactionId.set(jdbc.queryForObject("select txid_current()", Long.class));
            return refundClaimService.claim(refundId, takeoverAt);
        });
        assertNotNull(secondClaim);
        UUID tokenB = secondClaim.claimToken();
        assertNotEquals(tokenA, tokenB);
        assertNotEquals(firstTransactionId.get(), secondTransactionId.get(),
                "lease acquisition must use committed independent PostgreSQL transactions");
        assertEquals(tokenB.toString(), scalarString(
                "select claim_token::text from refund_transactions where id=?", refundId));
        assertEquals(2L, scalar("select attempt_count from refund_transactions where id=?", refundId));
        assertEquals("PROCESSING", scalarString("select status from refund_transactions where id=?", refundId));

        refundCompletionService.complete(refundId, tokenA,
                new RefundResult(true, "STALE-SUCCESS", null, "stale worker success", true), takeoverAt);
        refundCompletionService.complete(refundId, tokenA,
                new RefundResult(false, null, "STALE-FAILURE", "stale worker failure", true), takeoverAt);
        assertEquals("PROCESSING", scalarString("select status from refund_transactions where id=?", refundId));
        assertEquals(tokenB.toString(), scalarString(
                "select claim_token::text from refund_transactions where id=?", refundId));
        assertMoney("0.00", scalarMoney("select amount_refunded from payments where appointment_id=?",
                fixture.appointment().getId()));
        assertEquals(0L, scalar("select count(*) from doctor_financial_transactions where payment_id=? "
                + "and transaction_type='EARNING_REVERSAL'", paymentId(fixture)));

        refundCompletionService.complete(refundId, tokenB,
                new RefundResult(true, "MOCK-REFUND-LEASE-TAKEOVER", null, "confirmed", true),
                takeoverAt.plusSeconds(1));
        assertEquals("SUCCEEDED", scalarString("select status from refund_transactions where id=?", refundId));
        assertNull(scalarString("select claim_token::text from refund_transactions where id=?", refundId));
        assertEquals(0L, scalar("select case when claimed_at is null then 0 else 1 end "
                + "from refund_transactions where id=?", refundId));
        assertEquals(2L, scalar("select attempt_count from refund_transactions where id=?", refundId));
        assertMoney("450000.00", scalarMoney("select amount_refunded from payments where id=?", paymentId(fixture)));
        assertMoney("0.00", scalarMoney("select refund_reserved_amount from payments where id=?", paymentId(fixture)));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where payment_id=? "
                + "and transaction_type='EARNING_REVERSAL'", paymentId(fixture)));
        verify(paymentGateway, never()).refund(any(), any(), anyString());
    }

    @Test
    @DisplayName("patient refund query distinguishes persisted pending and processing states")
    void patientRefundQueryReportsPendingAndProcessingFromPostgres() {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO);
        Long refundId = createGatewayFundedRefund(fixture);
        Long paymentId = paymentId(fixture);
        var pending = refundQueryService.forPayment(paymentId, fixture.patient().getId(), RoleName.PATIENT,
                PageRequest.of(0, 20)).content().getFirst();
        assertEquals(RefundStatus.PENDING, pending.status());
        assertEquals("بازپرداخت در صف پردازش قرار دارد.", pending.statusMessage());

        var claim = refundClaimService.claim(refundId, Instant.now().plusSeconds(2));
        assertNotNull(claim);
        var processing = refundQueryService.forPayment(paymentId, fixture.patient().getId(), RoleName.PATIENT,
                PageRequest.of(0, 20)).content().getFirst();
        assertEquals(RefundStatus.PROCESSING, processing.status());
        assertEquals("بازپرداخت در حال پردازش است.", processing.statusMessage());
        assertFalse(pending.statusMessage().equals(processing.statusMessage()));
    }

    @Test
    @DisplayName("concurrent PostgreSQL claims execute one simulated refund claim")
    void concurrentClaimsDoNotClaimTheSameRefundTwice() throws Exception {
        Fixture fixture = fixture(PRICE, BigDecimal.ZERO);
        Long refundId = createGatewayFundedRefund(fixture);
        ConcurrentLinkedQueue<RefundClaimService.ClaimedRefund> claimResults = new ConcurrentLinkedQueue<>();
        Instant now = Instant.now().plusSeconds(2);

        RaceResult race = race(() -> {
            var claim = refundClaimService.claim(refundId, now);
            if (claim != null) {
                claimResults.add(claim);
            }
        });

        assertIndependentTransactions(race);
        assertEquals(2, race.outcomes().stream().filter(Outcome::succeeded).count(), race.toString());
        assertEquals(1, claimResults.size());
        assertEquals(1L, scalar("select attempt_count from refund_transactions where id=?", refundId));
        assertEquals("PROCESSING", scalarString("select status from refund_transactions where id=?", refundId));
        RefundClaimService.ClaimedRefund claim = claimResults.peek();
        refundCompletionService.complete(refundId, claim.claimToken(),
                new RefundResult(true, "MOCK-REFUND-CONCURRENT", null, "simulated", true),
                now.plusSeconds(1));
        assertEquals("SUCCEEDED", scalarString("select status from refund_transactions where id=?", refundId));
    }

    @Test
    @DisplayName("two PostgreSQL transactions cannot capture one wallet appointment twice")
    void concurrentWalletPaymentForSameAppointment() throws Exception {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        RaceResult race = race(() -> paymentService.payAppointmentFromWallet(
                fixture.patient().getId(), fixture.appointment().getId()));

        assertIndependentTransactions(race);
        assertEquals(1, race.outcomes().stream().filter(Outcome::succeeded).count(), race.toString());
        assertTrue(race.outcomes().stream().filter(o -> !o.succeeded())
                .allMatch(o -> o.failure() instanceof ConflictException), race.toString());
        assertMoney("500000.00", walletBalance(fixture));
        assertEquals(1L, scalar("select count(*) from payments where appointment_id=? and status='APPROVED'",
                fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from payment_allocations where appointment_id=? and allocation_type='DOCTOR_EARNING'",
                fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from payment_allocations where appointment_id=? and allocation_type='HAMYAR_COMMISSION'",
                fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from wallet_transactions where wallet_id=? and reference_type='APPOINTMENT_PAYMENT' and type='DEBIT'",
                fixture.wallet().getId()));
        assertMoney("500000.00", doctorBalance(fixture));
        assertMoney(fixture.platformOpeningBalance().toPlainString(),
                platformBalance());
    }

    @Test
    @DisplayName("independent wallet debits serialize and cannot overdraw the balance")
    void concurrentWalletDebitsCannotOverdraw() throws Exception {
        Fixture fixture = fixture(BigDecimal.ONE, new BigDecimal("100.00"));
        RaceResult race = race(() -> walletService.debit(fixture.patient().getId(),
                new BigDecimal("80.00"), "PG_RACE_DEBIT", nextReferenceId(), "race debit"));

        assertIndependentTransactions(race);
        assertEquals(1, race.outcomes().stream().filter(Outcome::succeeded).count(), race.toString());
        assertEquals(1, race.outcomes().stream().filter(o -> !o.succeeded()).count(), race.toString());
        assertMoney("20.00", walletBalance(fixture));
        assertEquals(2L, scalar("select count(*) from wallet_transactions where wallet_id=?",
                fixture.wallet().getId()));
        BigDecimal ledgerBalance = scalarMoney("select coalesce(sum(case when type='CREDIT' then amount else -amount end),0) from wallet_transactions where wallet_id=?",
                fixture.wallet().getId());
        assertMoney(walletBalance(fixture).toPlainString(), ledgerBalance);
    }

    @Test
    @DisplayName("concurrent cancellation reserves and credits one wallet refund without gateway execution")
    void concurrentCancellationCreditsWalletOnce() throws Exception {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());
        ensureCancellationPolicy(fixture.admin());
        RaceResult race = race(() -> cancelAsPatient(fixture));

        assertIndependentTransactions(race);
        assertEquals(1, race.outcomes().stream().filter(Outcome::succeeded).count(), race.toString());
        assertTrue(race.outcomes().stream().filter(o -> !o.succeeded())
                .allMatch(o -> o.failure() instanceof ConflictException), race.toString());
        assertMoney("950000.00", walletBalance(fixture));
        assertMoney("450000.00", scalarMoney("select amount_refunded from payments where appointment_id=?",
                fixture.appointment().getId()));
        assertMoney("0.00", scalarMoney("select refund_reserved_amount from payments where appointment_id=?",
                fixture.appointment().getId()));
        assertEquals("PARTIALLY_REFUNDED", scalarString(
                "select status from payments where appointment_id=?", fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from refund_transactions where cancellation_id in (select id from appointment_cancellations where appointment_id=?)",
                fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from refund_transactions where cancellation_id in (select id from appointment_cancellations where appointment_id=?) and execution_mode='WALLET' and status='SUCCEEDED'",
                fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from wallet_transactions where wallet_id=? and reference_type='APPOINTMENT_REFUND' and type='CREDIT'",
                fixture.wallet().getId()));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? and transaction_type='EARNING_REVERSAL'",
                fixture.appointment().getId()));
        assertMoney("35000.00", doctorBalance(fixture));
        assertMoney(fixture.platformOpeningBalance().add(new BigDecimal("15000.00")).toPlainString(),
                platformBalance());
        verify(paymentGateway, never()).refund(any(), any(), anyString());
    }

    @Test
    @DisplayName("PostgreSQL debt recovery reversal restores only the linked source allocation")
    void debtRecoveryAndFullRefundReconcileAgainstLedgers() {
        Fixture fixture = fixture(PRICE, WALLET_SEED, COMMISSION_RATE);
        setOpeningDebt(fixture, new BigDecimal("100000.00"));
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());

        Long paymentId = paymentId(fixture);
        Long doctorAllocationId = allocationId(paymentId, "DOCTOR_EARNING");
        assertMoney("400000.00", doctorBalance(fixture));
        assertMoney("0.00", doctorDebt(fixture));
        assertMoney(fixture.platformOpeningBalance().add(new BigDecimal("100000.00"))
                        .add(fixture.appointment().getCommissionAmount()).toPlainString(),
                platformBalance());
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where payment_id=? and transaction_type='DEBT_REPAID' and source_allocation_id=?",
                paymentId, doctorAllocationId));
        assertMoney("100000.00", scalarMoney("select amount from doctor_financial_transactions where payment_id=? and transaction_type='DEBT_REPAID' and source_allocation_id=?",
                paymentId, doctorAllocationId));
        assertMoney("400000.00", scalarMoney("select available_balance_after from doctor_financial_transactions "
                + "where source_allocation_id=? and transaction_type='DEBT_REPAID'", doctorAllocationId));
        assertMoney("0.00", scalarMoney("select outstanding_debt_after from doctor_financial_transactions "
                + "where source_allocation_id=? and transaction_type='DEBT_REPAID'", doctorAllocationId));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where source_allocation_id=? "
                + "and transaction_type='DEBT_REPAID'", doctorAllocationId));

        cancelAsSystem(fixture);

        assertMoney("1000000.00", walletBalance(fixture));
        assertMoney("0.00", doctorBalance(fixture));
        assertMoney("100000.00", doctorDebt(fixture));
        assertMoney(fixture.platformOpeningBalance().toPlainString(), platformBalance());
        assertMoney("500000.00", allocationAmount(paymentId, "DOCTOR_EARNING"));
        assertMoney("60000.00", allocationAmount(paymentId, "HAMYAR_COMMISSION"));
        assertMoney("560000.00", scalarMoney("select amount_refunded from payments where id=?", paymentId));
        assertMoney("560000.00", scalarMoney("select sum(amount) from refund_transactions where payment_id=? and status='SUCCEEDED'", paymentId));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where payment_id=? and transaction_type='EARNING_REVERSAL'",
                paymentId));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where payment_id=? and transaction_type='DEBT_CREATED' and reference_type='REFUND'",
                paymentId));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where payment_id=? and transaction_type='COMMISSION_REVERSAL'",
                paymentId));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where payment_id=? and transaction_type='REFUND_REVERSAL' and reference_type='DEBT_COLLECTION_REVERSAL'",
                paymentId));
        assertEquals(2L, scalar("select count(*) from payment_allocations where payment_id=?", paymentId));
        assertEquals(1L, scalar("select count(*) from wallet_transactions where reference_type='APPOINTMENT_REFUND' and reference_id=(select id from refund_transactions where payment_id=?) and type='CREDIT'",
                paymentId));
    }

    @Test
    @DisplayName("appointment earning smaller than debt is applied entirely to debt")
    void earningSmallerThanDebtLeavesNoAvailableBalanceAndOnlyOneRecovery() {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        setOpeningDebt(fixture, new BigDecimal("550000.00"));
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());

        Long paymentId = paymentId(fixture);
        Long allocationId = allocationId(paymentId, "DOCTOR_EARNING");
        assertMoney("0.00", doctorBalance(fixture));
        assertMoney("50000.00", doctorDebt(fixture));
        assertMoney("500000.00", scalarMoney("select amount from doctor_financial_transactions "
                + "where source_allocation_id=? and transaction_type='DEBT_REPAID'", allocationId));
        assertMoney("0.00", scalarMoney("select available_balance_after from doctor_financial_transactions "
                + "where source_allocation_id=? and transaction_type='DEBT_REPAID'", allocationId));
        assertMoney("50000.00", scalarMoney("select outstanding_debt_after from doctor_financial_transactions "
                + "where source_allocation_id=? and transaction_type='DEBT_REPAID'", allocationId));
        assertMoney(fixture.platformOpeningBalance().add(PRICE).toPlainString(), platformBalance());
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where source_allocation_id=? "
                + "and transaction_type='DEBT_REPAID'", allocationId));

        assertThrows(ConflictException.class, () -> paymentService.payAppointmentFromWallet(
                fixture.patient().getId(), fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where source_allocation_id=? "
                + "and transaction_type='DEBT_REPAID'", allocationId));
    }

    @Test
    @DisplayName("appointment earning exactly equal to debt clears debt without available credit")
    void earningExactlyEqualToDebtClearsItWithoutIncreasingAvailableBalance() {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        setOpeningDebt(fixture, new BigDecimal("500000.00"));
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());

        Long paymentId = paymentId(fixture);
        Long allocationId = allocationId(paymentId, "DOCTOR_EARNING");
        assertMoney("0.00", doctorBalance(fixture));
        assertMoney("0.00", doctorDebt(fixture));
        assertMoney("500000.00", scalarMoney("select amount from doctor_financial_transactions "
                + "where source_allocation_id=? and transaction_type='DEBT_REPAID'", allocationId));
        assertMoney("0.00", scalarMoney("select available_balance_after from doctor_financial_transactions "
                + "where payment_id=? and transaction_type='APPOINTMENT_EARNING'", paymentId));
        assertMoney("0.00", scalarMoney("select outstanding_debt_after from doctor_financial_transactions "
                + "where source_allocation_id=? and transaction_type='DEBT_REPAID'", allocationId));
        assertMoney(fixture.platformOpeningBalance().add(PRICE).toPlainString(), platformBalance());
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where source_allocation_id=? "
                + "and transaction_type='DEBT_REPAID'", allocationId));
    }

    @Test
    @DisplayName("withdrawal serialized before appointment income uses the pre-income debt limit")
    void withdrawalBeforeIncomeCannotSpendFutureDebtRecovery() throws Exception {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        setOpeningDebt(fixture, new BigDecimal("100000.00"));

        OrderedRace race = runOrderedTransactions(
                () -> assertThrows(BusinessRuleViolationException.class, () -> doctorWithdrawalService.create(
                        fixture.doctor().getUser().getId(), "income-race-before",
                        new DoctorWithdrawalRequest(new BigDecimal("100000.00"),
                                validWithdrawalCard(), validWithdrawalIban()))),
                () -> paymentService.payAppointmentFromWallet(
                        fixture.patient().getId(), fixture.appointment().getId()));

        assertEquals(2, Set.of(race.firstPid(), race.secondPid()).size());
        assertNotEquals(race.firstTransactionId(), race.secondTransactionId());
        assertFalse(race.first().succeeded(), "rejected pre-income withdrawal transaction must roll back");
        assertTrue(race.second().succeeded(), race.second().toString());
        assertMoney("400000.00", doctorBalance(fixture));
        assertMoney("0.00", doctorDebt(fixture));
        assertEquals(0L, scalar("select count(*) from doctor_withdrawals where doctor_id=?",
                fixture.doctor().getId()));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? "
                + "and transaction_type='DEBT_REPAID'", fixture.appointment().getId()));
        assertMoney("100000.00", scalarMoney("select amount from doctor_financial_transactions "
                + "where appointment_id=? and transaction_type='DEBT_REPAID'", fixture.appointment().getId()));
        assertMoney("400000.00", scalarMoney("select available_balance_after from doctor_financial_transactions "
                + "where appointment_id=? and transaction_type='APPOINTMENT_EARNING'", fixture.appointment().getId()));
    }

    @Test
    @DisplayName("withdrawal serialized after appointment income uses the post-recovery balance")
    void withdrawalAfterIncomeUsesPostRecoveryBalance() throws Exception {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        setOpeningDebt(fixture, new BigDecimal("100000.00"));

        OrderedRace race = runOrderedTransactions(
                () -> paymentService.payAppointmentFromWallet(
                        fixture.patient().getId(), fixture.appointment().getId()),
                () -> doctorWithdrawalService.create(fixture.doctor().getUser().getId(), "income-race-after",
                        new DoctorWithdrawalRequest(new BigDecimal("100000.00"),
                                validWithdrawalCard(), validWithdrawalIban())));

        assertEquals(2, Set.of(race.firstPid(), race.secondPid()).size());
        assertNotEquals(race.firstTransactionId(), race.secondTransactionId());
        assertTrue(race.first().succeeded(), race.first().toString());
        assertTrue(race.second().succeeded(), race.second().toString());
        assertMoney("300000.00", doctorBalance(fixture));
        assertMoney("0.00", doctorDebt(fixture));
        assertEquals(1L, scalar("select count(*) from doctor_withdrawals where doctor_id=?",
                fixture.doctor().getId()));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? "
                + "and transaction_type='DEBT_REPAID'", fixture.appointment().getId()));
        assertMoney("300000.00", scalarMoney("select available_balance_after from doctor_financial_transactions "
                + "where transaction_type='WITHDRAWAL' and account_id=(select id from doctor_financial_accounts "
                + "where doctor_id=?)", fixture.doctor().getId()));
    }

    @Test
    @DisplayName("withdrawal before refund reversal is followed by exact debt restoration")
    void withdrawalBeforeRefundReversalSerializesAndRestoresDebt() throws Exception {
        Fixture fixture = fixture(PRICE, WALLET_SEED, COMMISSION_RATE);
        setOpeningDebt(fixture, new BigDecimal("100000.00"));
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());

        OrderedRace race = runOrderedTransactions(
                () -> doctorWithdrawalService.create(fixture.doctor().getUser().getId(), "reversal-race-before",
                        new DoctorWithdrawalRequest(new BigDecimal("100000.00"),
                                validWithdrawalCard(), validWithdrawalIban())),
                () -> cancelAsSystem(fixture));

        assertEquals(2, Set.of(race.firstPid(), race.secondPid()).size());
        assertNotEquals(race.firstTransactionId(), race.secondTransactionId());
        assertTrue(race.first().succeeded(), race.first().toString());
        assertTrue(race.second().succeeded(), race.second().toString());
        assertMoney("0.00", doctorBalance(fixture));
        assertMoney("200000.00", doctorDebt(fixture));
        assertMoney(fixture.platformOpeningBalance().toPlainString(), platformBalance());
        assertMoney("300000.00", scalarMoney("select available_balance_after from doctor_financial_transactions "
                + "where transaction_type='WITHDRAWAL' and account_id=(select id from doctor_financial_accounts "
                + "where doctor_id=?)", fixture.doctor().getId()));
        assertMoney("200000.00", scalarMoney("select outstanding_debt_after from doctor_financial_transactions "
                + "where transaction_type='EARNING_REVERSAL' and payment_id=?", paymentId(fixture)));
        assertMoney("200000.00", scalarMoney("select amount from doctor_financial_transactions "
                + "where transaction_type='DEBT_CREATED' and reference_type='REFUND' and payment_id=?",
                paymentId(fixture)));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where payment_id=? "
                + "and transaction_type='COMMISSION_REVERSAL'", paymentId(fixture)));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where payment_id=? "
                + "and transaction_type='REFUND_REVERSAL'", paymentId(fixture)));
    }

    @Test
    @DisplayName("refund reversal before withdrawal reserves restored debt")
    void refundReversalBeforeWithdrawalRejectsDebtReservedFunds() throws Exception {
        Fixture fixture = fixture(PRICE, WALLET_SEED, COMMISSION_RATE);
        setOpeningDebt(fixture, new BigDecimal("100000.00"));
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());

        OrderedRace race = runOrderedTransactions(
                () -> cancelAsSystem(fixture),
                () -> assertThrows(BusinessRuleViolationException.class, () -> doctorWithdrawalService.create(
                        fixture.doctor().getUser().getId(), "reversal-race-after",
                        new DoctorWithdrawalRequest(new BigDecimal("100000.00"),
                                validWithdrawalCard(), validWithdrawalIban()))));

        assertEquals(2, Set.of(race.firstPid(), race.secondPid()).size());
        assertNotEquals(race.firstTransactionId(), race.secondTransactionId());
        assertTrue(race.first().succeeded(), race.first().toString());
        assertFalse(race.second().succeeded(), "post-reversal withdrawal must roll back");
        assertMoney("0.00", doctorBalance(fixture));
        assertMoney("100000.00", doctorDebt(fixture));
        assertMoney(fixture.platformOpeningBalance().toPlainString(), platformBalance());
        assertEquals(0L, scalar("select count(*) from doctor_withdrawals where doctor_id=?",
                fixture.doctor().getId()));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where payment_id=? "
                + "and transaction_type='EARNING_REVERSAL'", paymentId(fixture)));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where payment_id=? "
                + "and transaction_type='COMMISSION_REVERSAL'", paymentId(fixture)));
    }

    @Test
    @DisplayName("reversal after a valid withdrawal debits remaining proceeds and restores debt once")
    void reversalAfterPartialSpendingCreatesOnlyTheUncoveredDebt() {
        Fixture fixture = fixture(PRICE, WALLET_SEED, COMMISSION_RATE);
        setOpeningDebt(fixture, new BigDecimal("100000.00"));
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());
        doctorWithdrawalService.create(fixture.doctor().getUser().getId(), "partial-spend-before-refund",
                new DoctorWithdrawalRequest(new BigDecimal("100000.00"),
                        validWithdrawalCard(), validWithdrawalIban()));

        cancelAsSystem(fixture);
        Long paymentId = paymentId(fixture);
        Long refundId = scalar("select id from refund_transactions where payment_id=?", paymentId);
        Payment payment = payments.findById(paymentId).orElseThrow();
        var cancellation = cancellations.findByAppointmentId(fixture.appointment().getId()).orElseThrow();
        cancellationFinancialLedgerService.finalizeRefund(payment, cancellation, refundId);

        assertMoney("0.00", doctorBalance(fixture));
        assertMoney("200000.00", doctorDebt(fixture));
        assertMoney("300000.00", scalarMoney("select available_balance_after from doctor_financial_transactions "
                + "where transaction_type='WITHDRAWAL' and account_id=(select id from doctor_financial_accounts "
                + "where doctor_id=?)", fixture.doctor().getId()));
        assertMoney("0.00", scalarMoney("select available_balance_after from doctor_financial_transactions "
                + "where payment_id=? and transaction_type='EARNING_REVERSAL'", paymentId));
        assertMoney("200000.00", scalarMoney("select outstanding_debt_after from doctor_financial_transactions "
                + "where payment_id=? and transaction_type='EARNING_REVERSAL'", paymentId));
        assertMoney("200000.00", scalarMoney("select amount from doctor_financial_transactions "
                + "where payment_id=? and transaction_type='DEBT_CREATED' and reference_type='REFUND'", paymentId));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where payment_id=? "
                + "and transaction_type='EARNING_REVERSAL'", paymentId));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where payment_id=? "
                + "and transaction_type='DEBT_REPAID'", paymentId));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where payment_id=? "
                + "and transaction_type='COMMISSION_REVERSAL'", paymentId));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where payment_id=? "
                + "and transaction_type='REFUND_REVERSAL'", paymentId));
        assertMoney(fixture.platformOpeningBalance().toPlainString(), platformBalance());
    }

    @Test
    @DisplayName("a failed refund reversal rolls back wallet, payment, doctor, and platform mutations")
    void failedReversalLedgerInsertRollsBackAllFinancialEffects() {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        setOpeningDebt(fixture, new BigDecimal("100000.00"));
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());
        Long paymentId = paymentId(fixture);
        jdbc.execute("CREATE OR REPLACE FUNCTION test_reject_earning_reversal() RETURNS trigger "
                + "LANGUAGE plpgsql AS $$ BEGIN IF NEW.transaction_type='EARNING_REVERSAL' THEN "
                + "RAISE EXCEPTION 'injected reversal ledger failure'; END IF; RETURN NEW; END; $$");
        jdbc.execute("CREATE TRIGGER test_reject_earning_reversal BEFORE INSERT ON doctor_financial_transactions "
                + "FOR EACH ROW EXECUTE FUNCTION test_reject_earning_reversal()");

        try {
            assertThrows(RuntimeException.class, () -> cancelAsSystem(fixture));
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS test_reject_earning_reversal ON doctor_financial_transactions");
            jdbc.execute("DROP FUNCTION IF EXISTS test_reject_earning_reversal()");
        }

        assertMoney("400000.00", doctorBalance(fixture));
        assertMoney("0.00", doctorDebt(fixture));
        assertMoney("500000.00", walletBalance(fixture));
        assertMoney("0.00", scalarMoney("select amount_refunded from payments where id=?", paymentId));
        assertMoney("0.00", scalarMoney("select refund_reserved_amount from payments where id=?", paymentId));
        assertEquals("APPROVED", scalarString("select status from payments where id=?", paymentId));
        assertEquals(0L, scalar("select count(*) from appointment_cancellations where appointment_id=?",
                fixture.appointment().getId()));
        assertEquals(0L, scalar("select count(*) from doctor_financial_transactions where payment_id=? "
                + "and transaction_type='EARNING_REVERSAL'", paymentId));
        assertEquals(0L, scalar("select count(*) from platform_financial_transactions where payment_id=? "
                + "and transaction_type='COMMISSION_REVERSAL'", paymentId));
        assertMoney(fixture.platformOpeningBalance().add(new BigDecimal("100000.00")).toPlainString(),
                platformBalance());
    }

    @Test
    @DisplayName("legacy payment debt recovery without a source allocation is reversed once")
    void legacyDebtRecoveryFallbackRemainsTraceable() {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());
        Long paymentId = paymentId(fixture);
        Long allocationId = allocationId(paymentId, "DOCTOR_EARNING");
        recordLegacyDebtRecovery(fixture, paymentId, new BigDecimal("100000.00"));

        cancelAsSystem(fixture);

        assertMoney("0.00", doctorBalance(fixture));
        assertMoney("100000.00", doctorDebt(fixture));
        assertMoney(fixture.platformOpeningBalance().toPlainString(), platformBalance());
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where payment_id=? and transaction_type='DEBT_REPAID' and source_allocation_id is null",
                paymentId));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where payment_id=? and transaction_type='EARNING_REVERSAL' and reference_type='REFUND'",
                paymentId));
        assertEquals(0L, scalar("select count(*) from doctor_financial_transactions where source_allocation_id=? and transaction_type='DEBT_CREATED'",
                allocationId));
        assertMoney("1000000.00", walletBalance(fixture));
    }

    @Test
    @DisplayName("wallet payment and doctor cancellation acquire wallet before shared financial rows")
    void walletPaymentAndDoctorCancellationFollowWalletFirstLockOrder() throws Exception {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        ensureCancellationPolicy(fixture.admin());
        paymentService.payAppointmentFromWallet(fixture.patient().getId(), fixture.appointment().getId());
        Appointment competingAppointment = createSecondAppointment(fixture);
        AtomicInteger cancellationBackendPid = new AtomicInteger(-1);
        AtomicLong cancellationTransactionId = new AtomicLong(-1);
        AtomicLong paymentTransactionId = new AtomicLong(-1);
        CountDownLatch cancellationStarted = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Future<?> cancellation = null;
        Future<?> payment = null;

        try (Connection walletBlocker = dataSource.getConnection()) {
            walletBlocker.setAutoCommit(false);
            try (PreparedStatement lockWallet = walletBlocker.prepareStatement(
                    "select id from wallets where id=? for update")) {
                lockWallet.setLong(1, fixture.wallet().getId());
                try (var result = lockWallet.executeQuery()) {
                    assertTrue(result.next(), "fixture wallet must exist");
                }
            }

            cancellation = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        cancellationBackendPid.set(jdbc.queryForObject(
                                "select pg_backend_pid()", Integer.class));
                        cancellationTransactionId.set(jdbc.queryForObject(
                                "select txid_current()", Long.class));
                        cancellationStarted.countDown();
                        appointmentService.cancel(fixture.doctor().getUser().getId(),
                                fixture.appointment().getId(),
                                new CancelAppointmentRequest("PG wallet-first lock-order test"));
                    }));
            assertTrue(cancellationStarted.await(20, TimeUnit.SECONDS),
                    "cancellation transaction did not start");
            awaitBlockedOnWallet(cancellationBackendPid.get());

            // The cancellation is known to be blocked acquiring the wallet row. These NOWAIT
            // probes prove it has not retained a doctor, doctor-account, or platform lock first.
            assertFinancialRowsRemainAvailable(fixture);

            AtomicInteger paymentBackendPid = new AtomicInteger(-1);
            CountDownLatch paymentStarted = new CountDownLatch(1);
            payment = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        paymentBackendPid.set(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                        paymentTransactionId.set(jdbc.queryForObject("select txid_current()", Long.class));
                        paymentStarted.countDown();
                        paymentService.payAppointmentFromWallet(fixture.patient().getId(),
                                competingAppointment.getId());
                    }));
            assertTrue(paymentStarted.await(20, TimeUnit.SECONDS), "payment transaction did not start");
            awaitBlockedOnWallet(paymentBackendPid.get());
            assertTrue(cancellationBackendPid.get() != paymentBackendPid.get(),
                    "operations must use independent PostgreSQL connections");
            assertTrue(cancellationTransactionId.get() != paymentTransactionId.get(),
                    "operations must use independent PostgreSQL transactions");

            walletBlocker.rollback();
            cancellation.get(45, TimeUnit.SECONDS);
            payment.get(45, TimeUnit.SECONDS);
        } finally {
            if (cancellation != null && !cancellation.isDone()) {
                cancellation.cancel(true);
            }
            if (payment != null && !payment.isDone()) {
                payment.cancel(true);
            }
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS),
                    "lock-order test workers did not terminate");
        }

        assertMoney("500000.00", walletBalance(fixture));
        assertEquals("CANCELLED", scalarString("select status from appointments where id=?",
                fixture.appointment().getId()));
        assertEquals("APPROVED", scalarString("select status from payments where appointment_id=?",
                competingAppointment.getId()));
        Long cancelledPaymentId = paymentId(fixture);
        assertMoney("500000.00", scalarMoney("select amount_refunded from payments where id=?",
                cancelledPaymentId));
        assertMoney("500000.00", scalarMoney("select sum(amount) from refund_transactions "
                        + "where payment_id=? and status='SUCCEEDED'", cancelledPaymentId));
        assertEquals(1L, scalar("select count(*) from wallet_transactions where wallet_id=? "
                        + "and reference_type='APPOINTMENT_REFUND' and type='CREDIT'", fixture.wallet().getId()));
        assertEquals(2L, scalar("select count(*) from wallet_transactions where wallet_id=? "
                        + "and reference_type='APPOINTMENT_PAYMENT' and type='DEBIT'", fixture.wallet().getId()));
        assertEquals(2L, scalar("select count(*) from payment_allocations where appointment_id in (?,?) "
                        + "and allocation_type='DOCTOR_EARNING'", fixture.appointment().getId(), competingAppointment.getId()));
        assertEquals(2L, scalar("select count(*) from payment_allocations where appointment_id in (?,?) "
                        + "and allocation_type='HAMYAR_COMMISSION'", fixture.appointment().getId(), competingAppointment.getId()));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? "
                        + "and transaction_type='EARNING_REVERSAL'", fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? "
                        + "and transaction_type='CANCELLATION_PENALTY'", fixture.appointment().getId()));
        BigDecimal debtRecoveredDuringRace = scalarMoney("select coalesce(sum(amount),0) "
                + "from doctor_financial_transactions where payment_id=(select id from payments "
                + "where appointment_id=?) and transaction_type='DEBT_REPAID'", competingAppointment.getId());
        assertTrue(debtRecoveredDuringRace.compareTo(BigDecimal.ZERO) == 0
                        || debtRecoveredDuringRace.compareTo(new BigDecimal("50000.00")) == 0,
                "the serialized order may either precede or follow cancellation-created debt");
        assertMoney(new BigDecimal("450000.00").toPlainString(), doctorBalance(fixture));
        assertMoney("0.00", doctorDebt(fixture));
        assertMoney(fixture.platformOpeningBalance().add(new BigDecimal("50000.00"))
                        .add(debtRecoveredDuringRace).toPlainString(), platformBalance());
        assertEquals(0L, scalar("select count(*) from platform_financial_transactions where appointment_id=? "
                        + "and transaction_type='COMMISSION_REVERSAL'", fixture.appointment().getId()),
                "zero-commission fixture collects no commission, so no commission reversal row is posted");
        assertEquals(0L, scalar("select count(*) from refund_transactions where payment_id=? "
                        + "and execution_mode <> 'WALLET'", cancelledPaymentId));
        verify(paymentGateway, never()).refund(any(), any(), anyString());
    }

    @Test
    @DisplayName("different-patient wallet payment completes while doctor cancellation waits on its wallet")
    void differentPatientWalletPaymentAndDoctorCancellationDoNotInvertLocks() throws Exception {
        Fixture cancellationFixture = fixture(PRICE, WALLET_SEED);
        ensureCancellationPolicy(cancellationFixture.admin());
        paymentService.payAppointmentFromWallet(cancellationFixture.patient().getId(),
                cancellationFixture.appointment().getId());
        WalletAppointment otherPatient = createOtherPatientAppointment(cancellationFixture);
        AtomicInteger cancellationPid = new AtomicInteger(-1);
        AtomicInteger paymentPid = new AtomicInteger(-1);
        AtomicLong cancellationTransactionId = new AtomicLong(-1);
        AtomicLong paymentTransactionId = new AtomicLong(-1);
        CountDownLatch cancellationStarted = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Future<?> cancellation = null;
        Future<?> payment = null;

        try (Connection walletBlocker = dataSource.getConnection()) {
            walletBlocker.setAutoCommit(false);
            lockNowait(walletBlocker, "select id from wallets where id=? for update",
                    cancellationFixture.wallet().getId());

            cancellation = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        cancellationPid.set(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                        cancellationTransactionId.set(jdbc.queryForObject("select txid_current()", Long.class));
                        cancellationStarted.countDown();
                        appointmentService.cancel(cancellationFixture.doctor().getUser().getId(),
                                cancellationFixture.appointment().getId(),
                                new CancelAppointmentRequest("PG distinct-wallet lock-order test"));
                    }));
            assertTrue(cancellationStarted.await(20, TimeUnit.SECONDS));
            awaitBlockedOnWallet(cancellationPid.get());
            assertFinancialRowsRemainAvailable(cancellationFixture);

            CountDownLatch paymentStarted = new CountDownLatch(1);
            payment = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        paymentPid.set(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                        paymentTransactionId.set(jdbc.queryForObject("select txid_current()", Long.class));
                        paymentStarted.countDown();
                        paymentService.payAppointmentFromWallet(otherPatient.patient().getId(),
                                otherPatient.appointment().getId());
                    }));
            assertTrue(paymentStarted.await(20, TimeUnit.SECONDS));
            payment.get(45, TimeUnit.SECONDS);
            assertTrue(cancellationPid.get() != paymentPid.get(),
                    "operations must use independent PostgreSQL connections");
            assertTrue(cancellationTransactionId.get() != paymentTransactionId.get(),
                    "operations must use independent PostgreSQL transactions");

            walletBlocker.rollback();
            cancellation.get(45, TimeUnit.SECONDS);
        } finally {
            if (cancellation != null && !cancellation.isDone()) {
                cancellation.cancel(true);
            }
            if (payment != null && !payment.isDone()) {
                payment.cancel(true);
            }
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS),
                    "distinct-wallet lock-order workers did not terminate");
        }

        assertMoney("1000000.00", walletBalance(cancellationFixture));
        assertMoney("0.00", scalarMoney("select balance from wallets where id=?", otherPatient.wallet().getId()));
        assertEquals("CANCELLED", scalarString("select status from appointments where id=?",
                cancellationFixture.appointment().getId()));
        assertEquals("APPROVED", scalarString("select status from payments where appointment_id=?",
                otherPatient.appointment().getId()));
        Long refundPaymentId = paymentId(cancellationFixture);
        assertMoney("500000.00", scalarMoney("select amount_refunded from payments where id=?", refundPaymentId));
        assertEquals(1L, scalar("select count(*) from wallet_transactions where wallet_id=? "
                        + "and reference_type='APPOINTMENT_REFUND' and type='CREDIT'",
                cancellationFixture.wallet().getId()));
        assertEquals(1L, scalar("select count(*) from wallet_transactions where wallet_id=? "
                        + "and reference_type='APPOINTMENT_PAYMENT' and type='DEBIT'", otherPatient.wallet().getId()));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? "
                        + "and transaction_type='EARNING_REVERSAL'", cancellationFixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? "
                        + "and transaction_type='CANCELLATION_PENALTY'", cancellationFixture.appointment().getId()));
        assertMoney("450000.00", doctorBalance(cancellationFixture));
        assertMoney("0.00", doctorDebt(cancellationFixture));
        // Under the zero-commission fixture the platform receives only the doctor cancellation penalty.
        assertMoney(cancellationFixture.platformOpeningBalance().add(new BigDecimal("50000.00")).toPlainString(),
                platformBalance());
        verify(paymentGateway, never()).refund(any(), any(), anyString());
    }

    @Test
    @DisplayName("wallet payment confirms PENDING_PAYMENT, finalizes reminder and notifications, and posts ledgers")
    void walletPaymentConfirmsPendingPaymentAndFinalizes() {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        markPendingPayment(fixture.appointment().getId(), Instant.now().plusSeconds(900));

        var response = paymentService.payAppointmentFromWallet(fixture.patient().getId(),
                fixture.appointment().getId());

        assertEquals(fixture.appointment().getId(), response.appointmentId());
        assertEquals(AppointmentStatus.CONFIRMED, response.appointmentStatus());
        assertEquals("CONFIRMED", scalarString("select status from appointments where id=?",
                fixture.appointment().getId()));
        assertNull(jdbc.queryForObject("select payment_expires_at from appointments where id=?",
                Timestamp.class, fixture.appointment().getId()));
        Long pid = paymentId(fixture);
        assertEquals("APPROVED", scalarString("select status from payments where id=?", pid));
        assertMoney(PRICE.toPlainString(), scalarMoney("select captured_amount from payments where id=?", pid));
        assertMoney("500000.00", walletBalance(fixture));
        assertMoney(PRICE.toPlainString(), scalarMoney("select sum(amount) from payment_allocations "
                + "where appointment_id=?", fixture.appointment().getId()));
        assertMoney("500000.00", doctorBalance(fixture));
        assertMoney(fixture.platformOpeningBalance().toPlainString(),
                platformBalance());
        assertEquals(1L, scalar("select count(*) from reminders where appointment_id=?",
                fixture.appointment().getId()));
        assertEquals(2L, scalar("select count(*) from notifications where entity_type='APPOINTMENT' "
                + "and entity_id=? and type='APPOINTMENT_BOOKED'", fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from notifications where entity_type='APPOINTMENT' "
                + "and entity_id=? and type='APPOINTMENT_BOOKED' and user_id=?",
                fixture.appointment().getId(), fixture.patient().getId()));
        assertEquals(1L, scalar("select count(*) from notifications where entity_type='APPOINTMENT' "
                + "and entity_id=? and type='APPOINTMENT_BOOKED' and user_id=?",
                fixture.appointment().getId(), fixture.doctor().getUser().getId()));
        assertEquals(0L, scalar("select count(*) from virtual_sessions where appointment_id=?",
                fixture.appointment().getId()));
    }

    @Test
    @DisplayName("wallet payment of a virtual hold returns CONFIRMED, reminderIds and session info")
    void walletPaymentOfVirtualAppointmentExposesReminderAndSessionInfo() {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        var preference = preferences.findByUserId(fixture.patient().getId())
                .orElseGet(() -> preferences.saveAndFlush(
                        new ir.ArkByte.hamyar.user.domain.UserPreference(fixture.patient())));
        preference.setReminderLeadTimeMinutes(5);
        preferences.saveAndFlush(preference);
        Instant start = Instant.now().plusSeconds(600);
        AvailabilitySlot slot = new AvailabilitySlot(fixture.doctor(), start, start.plusSeconds(1800),
                SlotSessionType.VIRTUAL);
        slot.setMeetingUrl("https://meet.example.test/hamyar-virtual");
        slot = slots.saveAndFlush(slot);
        Appointment appointment = new Appointment(fixture.patient(), fixture.doctor(), slot,
                slot.getStartAt(), slot.getEndAt(), ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.PENDING_PAYMENT);
        appointment.setPaymentExpiresAt(Instant.now().plusSeconds(900));
        snapshotAppointment(appointment, PRICE, commissionPolicies
                .findFirstByActiveTrueOrderByVersionDesc().orElseThrow());
        appointment = appointments.saveAndFlush(appointment);

        paymentService.payAppointmentFromWallet(fixture.patient().getId(), appointment.getId());

        var detail = appointmentService.get(fixture.patient().getId(), appointment.getId());
        assertEquals(AppointmentStatus.CONFIRMED, detail.status());
        assertEquals(ConsultationType.VIRTUAL, detail.sessionType());
        assertEquals(1, detail.reminderIds().size());
        assertEquals(1L, scalar("select count(*) from virtual_sessions where appointment_id=?",
                appointment.getId()));
        var session = sessionService.session(fixture.patient().getId(), appointment.getId());
        assertEquals(AppointmentStatus.CONFIRMED, session.status());
        assertEquals(ConsultationType.VIRTUAL, session.sessionType());
        assertEquals("https://meet.example.test/hamyar-virtual", jdbc.queryForObject(
                "select meeting_url from availability_slots where id=?", String.class, slot.getId()),
                "reading the session must not change the stored slot link");
        // JaaS is disabled in this test profile. The accepted session contract returns the
        // persisted session data with no join URL and no meeting token while JaaS is disabled.
        assertNull(session.joinUrl(),
                "JaaS is disabled, so the session must not expose a join URL");
        assertNull(session.meeting(),
                "JaaS is disabled, so the session must not expose meeting data");
    }

    @Test
    @DisplayName("full flow: booking, wallet payment, cancellation policy and wallet refund with ledgers")
    void fullBookingWalletPaymentAndCancellationRefundFlow() {
        Fixture fixture = fixture(PRICE, WALLET_SEED, COMMISSION_RATE);
        ensureCancellationPolicy(fixture.admin());
        jdbc.update("update doctors set fee_in_person=? where id=?", PRICE, fixture.doctor().getId());
        Instant start = Instant.now().plusSeconds(3L * 24 * 60 * 60);
        AvailabilitySlot slot = new AvailabilitySlot(fixture.doctor(), start, start.plusSeconds(1800),
                SlotSessionType.IN_PERSON);
        slot.setLocationAddress("PG booking flow clinic");
        slot = slots.saveAndFlush(slot);

        var booked = appointmentService.book(fixture.patient().getId(), new BookAppointmentRequest(
                fixture.doctor().getId(), slot.getId(), ConsultationType.IN_PERSON, null, null));
        assertEquals(AppointmentStatus.PENDING_PAYMENT, booked.status());
        assertMoney("560000.00", booked.priceAmount());

        var paid = paymentService.payAppointmentFromWallet(fixture.patient().getId(), booked.id());
        assertEquals(AppointmentStatus.CONFIRMED, paid.appointmentStatus());
        assertEquals("CONFIRMED", scalarString("select status from appointments where id=?", booked.id()));
        Long pid = scalar("select id from payments where appointment_id=?", booked.id());
        assertMoney("500000.00", doctorBalance(fixture));
        assertMoney(fixture.platformOpeningBalance().add(new BigDecimal("60000.00")).toPlainString(),
                platformBalance());
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? "
                + "and transaction_type='APPOINTMENT_EARNING'", booked.id()));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where appointment_id=? "
                + "and transaction_type='APPOINTMENT_COMMISSION'", booked.id()));

        var cancelled = appointmentService.cancel(fixture.patient().getId(), booked.id(),
                new CancelAppointmentRequest("PG cancellation after wallet payment"));
        assertEquals(AppointmentStatus.CANCELLED, cancelled.status());
        assertMoney("944000.00", walletBalance(fixture));
        assertMoney("504000.00", scalarMoney("select amount from refund_transactions "
                + "where payment_id=? and status='SUCCEEDED'", pid));
        assertEquals(1L, scalar("select count(*) from wallet_transactions where wallet_id=? "
                + "and reference_type='APPOINTMENT_REFUND' and type='CREDIT'", fixture.wallet().getId()));
        assertEquals(1L, scalar("select count(*) from payment_allocations where payment_id=? "
                + "and allocation_type='DOCTOR_EARNING'", pid));
        assertEquals(1L, scalar("select count(*) from payment_allocations where payment_id=? "
                + "and allocation_type='HAMYAR_COMMISSION'", pid));
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where appointment_id=? "
                + "and transaction_type='EARNING_REVERSAL'", booked.id()));
        assertEquals(1L, scalar("select count(*) from platform_financial_transactions where appointment_id=? "
                + "and transaction_type='COMMISSION_REVERSAL'", booked.id()));
    }

    @Test
    @DisplayName("finalize failure rolls back wallet debit, payment, allocation and appointment confirmation")
    void walletPaymentRollsBackCompletelyWhenFinalizeFails() {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        Long appointmentId = fixture.appointment().getId();
        markPendingPayment(appointmentId, Instant.now().plusSeconds(900));
        jdbc.execute("DROP TRIGGER IF EXISTS test_fail_reminder_insert ON reminders");
        jdbc.execute("CREATE OR REPLACE FUNCTION test_reject_reminder_insert() RETURNS trigger "
                + "LANGUAGE plpgsql AS $$ BEGIN IF NEW.appointment_id = " + appointmentId
                + " THEN RAISE EXCEPTION 'injected finalize failure'; END IF; RETURN NEW; END; $$");
        jdbc.execute("CREATE TRIGGER test_fail_reminder_insert BEFORE INSERT ON reminders "
                + "FOR EACH ROW EXECUTE FUNCTION test_reject_reminder_insert()");
        try {
            assertThrows(RuntimeException.class, () -> paymentService.payAppointmentFromWallet(
                    fixture.patient().getId(), appointmentId));
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS test_fail_reminder_insert ON reminders");
            jdbc.execute("DROP FUNCTION IF EXISTS test_reject_reminder_insert()");
        }

        assertEquals("PENDING_PAYMENT", scalarString("select status from appointments where id=?", appointmentId));
        assertNotNull(jdbc.queryForObject("select payment_expires_at from appointments where id=?",
                Timestamp.class, appointmentId));
        assertMoney(WALLET_SEED.toPlainString(), walletBalance(fixture));
        assertEquals(0L, scalar("select count(*) from payments where appointment_id=?", appointmentId));
        assertEquals(0L, scalar("select count(*) from payment_allocations where appointment_id=?", appointmentId));
        assertEquals(0L, scalar("select count(*) from doctor_financial_transactions where appointment_id=?", appointmentId));
        assertEquals(0L, scalar("select count(*) from platform_financial_transactions where appointment_id=?", appointmentId));
                assertEquals(0L, scalar("select count(*) from wallet_transactions where wallet_id=? "
                + "and reference_type='APPOINTMENT_PAYMENT'", fixture.wallet().getId()));
        assertEquals(0L, scalar("select count(*) from reminders where appointment_id=?", appointmentId));
        assertEquals(0L, scalar("select count(*) from notifications where entity_type='APPOINTMENT' "
                + "and entity_id=?", appointmentId));
    }

    @Test
    @DisplayName("two concurrent wallet payments on one appointment confirm exactly once without deadlock")
    void concurrentWalletPaymentsConfirmExactlyOnce() throws Exception {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        markPendingPayment(fixture.appointment().getId(), Instant.now().plusSeconds(900));

        RaceResult race = race(() -> paymentService.payAppointmentFromWallet(
                fixture.patient().getId(), fixture.appointment().getId()));

        assertIndependentTransactions(race);
        long successes = race.outcomes().stream().filter(Outcome::succeeded).count();
        assertEquals(1L, successes, "exactly one wallet payment must succeed");
        assertEquals(1, race.outcomes().stream().filter(outcome -> !outcome.succeeded()
                && outcome.failure() instanceof ConflictException).count());
        Long pid = paymentId(fixture);
        assertEquals("APPROVED", scalarString("select status from payments where id=?", pid));
        assertEquals("CONFIRMED", scalarString("select status from appointments where id=?",
                fixture.appointment().getId()));
        assertMoney("500000.00", walletBalance(fixture));
        assertEquals(1L, scalar("select count(*) from payments where appointment_id=?",
                fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from wallet_transactions where wallet_id=? "
                + "and reference_type='APPOINTMENT_PAYMENT' and type='DEBIT'", fixture.wallet().getId()));
        assertMoney(PRICE.toPlainString(), scalarMoney("select sum(amount) from payment_allocations "
                + "where appointment_id=?", fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from reminders where appointment_id=?",
                fixture.appointment().getId()));
    }

    @Test
    @DisplayName("concurrent wallet payment and lazy expiry never both win and never debit an expired appointment")
    void concurrentWalletPaymentAndExpiryNeverBothWin() throws Exception {
        Fixture fixture = fixture(PRICE, WALLET_SEED);
        Long appointmentId = fixture.appointment().getId();
        markPendingPayment(appointmentId, Instant.now().plusMillis(150));

        List<Outcome> outcomes = racePair(
                () -> paymentService.payAppointmentFromWallet(fixture.patient().getId(), appointmentId),
                () -> appointmentExpiryLockService.expireDue(null, fixture.patient().getId(), null,
                        Instant.now()));

        boolean walletSucceeded = outcomes.get(0).succeeded();
        String status = scalarString("select status from appointments where id=?", appointmentId);
        if (walletSucceeded) {
            assertEquals("CONFIRMED", status);
            Long pid = paymentId(fixture);
            assertEquals("APPROVED", scalarString("select status from payments where id=?", pid));
            assertMoney("500000.00", walletBalance(fixture));
            assertEquals(1L, scalar("select count(*) from payments where appointment_id=?", appointmentId));
            assertMoney(PRICE.toPlainString(), scalarMoney("select sum(amount) from payment_allocations "
                    + "where appointment_id=?", appointmentId));
        } else {
            assertTrue(outcomes.get(0).failure() instanceof ConflictException);
            assertEquals("EXPIRED", status);
            assertMoney(WALLET_SEED.toPlainString(), walletBalance(fixture));
            assertEquals(0L, scalar("select count(*) from payments where appointment_id=?", appointmentId));
            assertEquals(0L, scalar("select count(*) from payment_allocations where appointment_id=?", appointmentId));
            assertEquals(0L, scalar("select count(*) from doctor_financial_transactions where appointment_id=?", appointmentId));
            assertEquals(0L, scalar("select count(*) from platform_financial_transactions where appointment_id=?", appointmentId));
        }
    }

    @Test
    @DisplayName("slot deletion removes only expired appointments without dependent records")
    void slotDeletionLimitsExpiredRowsWithDependents() {
        Fixture clean = fixture(PRICE, WALLET_SEED);
        jdbc.update("update appointments set status='EXPIRED', payment_expires_at=? where id=?",
                Timestamp.from(Instant.now().minusSeconds(60)), clean.appointment().getId());

        availabilitySlotService.delete(clean.doctor().getUser().getId(), clean.appointment().getSlot().getId());

        assertEquals(0L, scalar("select count(*) from appointments where id=?", clean.appointment().getId()));
        assertEquals(0L, scalar("select count(*) from availability_slots where id=?",
                clean.appointment().getSlot().getId()));

        Fixture dependent = fixture(PRICE, WALLET_SEED);
        markPendingPayment(dependent.appointment().getId(), Instant.now().plusSeconds(900));
        initiateGatewayAppointment(dependent);
        jdbc.update("update appointments set status='EXPIRED' where id=?", dependent.appointment().getId());

        ConflictException exception = assertThrows(ConflictException.class,
                () -> availabilitySlotService.delete(dependent.doctor().getUser().getId(),
                        dependent.appointment().getSlot().getId()));

        assertEquals("BIZ-004", exception.getCode());
        assertTrue(exception.getMessage().contains("سابقه مالی یا رکورد وابسته"));
        assertEquals(1L, scalar("select count(*) from appointments where id=?", dependent.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from availability_slots where id=?",
                dependent.appointment().getSlot().getId()));
        assertEquals(1L, scalar("select count(*) from payments where appointment_id=?",
                dependent.appointment().getId()));
    }

    @Test
    @DisplayName("patient and doctor registration rollback fully when account provisioning fails")
    void registrationProvisioningFailuresRollbackUserProfileAndWallet() {
        String patientEmail = "rollback-patient-" + UUID.randomUUID() + "@example.test";
        installWalletFailureTrigger(patientEmail);
        try {
            assertThrows(RuntimeException.class, () -> authService.register(new RegisterRequest(
                    patientEmail, "Secret1234", "Rollback Patient", nextNationalId(), "09120000000",
                    RoleName.PATIENT, LocalDate.of(1990, 1, 1), "test-token")));
        } finally {
            removeTrigger("test_fail_wallet_insert", "test_reject_wallet_provisioning");
        }
        assertEquals(0L, countByEmail("users", patientEmail));
        assertEquals(0L, countRelatedByEmail("user_preferences", "user_id", patientEmail));
        assertEquals(0L, countRelatedByEmail("wallets", "user_id", patientEmail));

        String doctorEmail = "rollback-doctor-" + UUID.randomUUID() + "@example.test";
        installDoctorAccountFailureTrigger(doctorEmail);
        try {
            assertThrows(RuntimeException.class, () -> authService.registerDoctor(doctorRequest(doctorEmail)));
        } finally {
            removeTrigger("test_fail_doctor_account_insert", "test_reject_doctor_account_provisioning");
        }
        assertEquals(0L, countByEmail("users", doctorEmail));
        assertEquals(0L, countRelatedByEmail("user_preferences", "user_id", doctorEmail));
        assertEquals(0L, countRelatedByEmail("doctors", "user_id", doctorEmail));
        assertEquals(0L, countDoctorAccountsByEmail(doctorEmail));
    }

    @Test
    @DisplayName("successful registration provisions exactly the matching account and keeps doctor pending")
    void registrationCreatesOneAccountOfTheCorrectType() {
        String patientEmail = "provision-patient-" + UUID.randomUUID() + "@example.test";
        authService.register(new RegisterRequest(patientEmail, "Secret1234", "Patient", nextNationalId(),
                "09120000000", RoleName.PATIENT, LocalDate.of(1990, 1, 1), "test-token"));
        Long patientId = userId(patientEmail);
        assertEquals(1L, scalar("select count(*) from wallets where user_id=?", patientId));
        assertMoney("0.00", scalarMoney("select balance from wallets where user_id=?", patientId));
        assertEquals(0L, scalar("select count(*) from doctor_financial_accounts a join doctors d on d.id=a.doctor_id where d.user_id=?",
                patientId));

        String doctorEmail = "provision-doctor-" + UUID.randomUUID() + "@example.test";
        authService.registerDoctor(doctorRequest(doctorEmail));
        Long doctorUserId = userId(doctorEmail);
        assertEquals(1L, scalar("select count(*) from doctor_financial_accounts a join doctors d on d.id=a.doctor_id where d.user_id=?",
                doctorUserId));
        assertMoney("0.00", scalarMoney("select a.available_balance from doctor_financial_accounts a join doctors d on d.id=a.doctor_id where d.user_id=?",
                doctorUserId));
        assertMoney("0.00", scalarMoney("select a.outstanding_debt from doctor_financial_accounts a join doctors d on d.id=a.doctor_id where d.user_id=?",
                doctorUserId));
        assertEquals("PENDING", scalarString("select d.verification_status from doctors d where d.user_id=?",
                doctorUserId));
        assertEquals(0L, scalar("select count(*) from wallets where user_id=?", doctorUserId));
    }

    private void markPendingPayment(Long appointmentId, Instant expiresAt) {
        jdbc.update("update appointments set status='PENDING_PAYMENT', payment_expires_at=? where id=?",
                Timestamp.from(expiresAt), appointmentId);
    }

    private List<Outcome> racePair(Runnable firstWork, Runnable secondWork) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CyclicBarrier barrier = new CyclicBarrier(2);
        Future<Outcome> first = executor.submit(() -> raceTask(firstWork, ready, start, barrier));
        Future<Outcome> second = executor.submit(() -> raceTask(secondWork, ready, start, barrier));
        try {
            assertTrue(ready.await(20, TimeUnit.SECONDS), "workers did not open independent transactions");
            start.countDown();
            return List.of(first.get(45, TimeUnit.SECONDS), second.get(45, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS),
                    "race workers did not terminate");
        }
    }

    private Outcome raceTask(Runnable work, CountDownLatch ready, CountDownLatch start,
                             CyclicBarrier barrier) {
        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                ready.countDown();
                await(start);
                await(barrier);
                work.run();
            });
            return new Outcome(true, null);
        } catch (Throwable failure) {
            return new Outcome(false, failure);
        }
    }

    private Appointment createSecondAppointment(Fixture fixture) {
        return createAppointment(fixture.patient(), fixture.doctor(), "PG lock-order test clinic");
    }

    private WalletAppointment createOtherPatientAppointment(Fixture fixture) {
        User patient = saveUser(RoleName.PATIENT, "other-patient");
        Wallet wallet = wallets.saveAndFlush(new Wallet(patient));
        walletService.credit(patient.getId(), new BigDecimal("500000.00"), "PG_TEST_TOP_UP",
                nextReferenceId(), "other patient test seed");
        return new WalletAppointment(patient, wallet,
                createAppointment(patient, fixture.doctor(), "PG distinct-wallet test clinic"));
    }

    private Appointment createAppointment(User patient, Doctor doctor, String address) {
        Instant start = Instant.now().plusSeconds(32L * 24 * 60 * 60);
        AvailabilitySlot slot = new AvailabilitySlot(doctor, start,
                start.plusSeconds(1800), SlotSessionType.IN_PERSON);
        slot.setLocationAddress(address);
        slot = slots.saveAndFlush(slot);
        Appointment appointment = new Appointment(patient, doctor, slot,
                slot.getStartAt(), slot.getEndAt(), ConsultationType.IN_PERSON);
        snapshotAppointment(appointment, PRICE, commissionPolicies
                .findFirstByActiveTrueOrderByVersionDesc().orElseThrow());
        return appointments.saveAndFlush(appointment);
    }

    private void awaitBlockedOnWallet(int backendPid) throws InterruptedException {
        awaitBlockedOnQuery(backendPid, "wallets");
    }

    private void awaitBlockedOnQuery(int backendPid, String queryFragment) throws InterruptedException {
        assertTrue(backendPid > 0, "worker PostgreSQL backend PID must be captured");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            Long waiting = jdbc.queryForObject("select count(*) from pg_stat_activity where pid=? "
                            + "and wait_event_type='Lock' and lower(query) like ?",
                    Long.class, backendPid, "%" + queryFragment.toLowerCase() + "%");
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("PostgreSQL backend " + backendPid
                + " never entered a lock wait for query fragment " + queryFragment);
    }

    private void assertFinancialRowsRemainAvailable(Fixture fixture) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                lockNowait(connection, "select id from doctors where id=? for update nowait",
                        fixture.doctor().getId());
                lockNowait(connection, "select id from doctor_financial_accounts where doctor_id=? for update nowait",
                        fixture.doctor().getId());
                lockNowait(connection, "select id from platform_financial_accounts where id=1 for update nowait");
            } finally {
                connection.rollback();
            }
        }
    }

    private static void lockNowait(Connection connection, String sql, Object... parameters) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }
            try (var result = statement.executeQuery()) {
                assertTrue(result.next(), "financial row must exist for NOWAIT lock probe");
            }
        }
    }

    private InitiatedAppointmentPayment initiateGatewayAppointment(Fixture fixture) {
        String authority = "PG-CAPTURE-" + UUID.randomUUID();
        when(paymentGateway.gatewayName()).thenReturn("MOCK");
        when(paymentGateway.initiate(any(Payment.class)))
                .thenReturn(new PaymentInitResult(authority, null, "http://mock.invalid/pay"));
        var response = paymentService.initiateAppointment(fixture.patient().getId(),
                fixture.appointment().getId());
        return new InitiatedAppointmentPayment(response.paymentId(), authority);
    }

    private void assertNoCapturedFinancialEffects(Fixture fixture) {
        Long appointmentId = fixture.appointment().getId();
        assertMoney("0.00", scalarMoney("select coalesce(sum(captured_amount),0) from payments "
                + "where appointment_id=?", appointmentId));
        assertEquals(0L, scalar("select count(*) from payments where appointment_id=? and status='APPROVED'",
                appointmentId));
        assertEquals("PENDING", scalarString("select status from appointments where id=?", appointmentId));
        assertEquals(0L, scalar("select count(*) from payment_allocations where appointment_id=?", appointmentId));
        assertEquals(0L, scalar("select count(*) from doctor_financial_transactions where appointment_id=?",
                appointmentId));
        assertEquals(0L, scalar("select count(*) from platform_financial_transactions where appointment_id=?",
                appointmentId));
        assertEquals(0L, scalar("select count(*) from wallet_transactions where reference_type='APPOINTMENT_PAYMENT' "
                + "and reference_id in (select id from payments where appointment_id=?)", appointmentId));
        assertMoney(fixture.wallet().getBalance().toPlainString(), walletBalance(fixture));
        assertMoney("0.00", doctorBalance(fixture));
        assertMoney("0.00", doctorDebt(fixture));
        assertMoney(fixture.platformOpeningBalance().toPlainString(), platformBalance());
    }

    private void assertAppointmentPaymentCapturedOnce(Fixture fixture, Long paymentId,
                                                       Set<String> expectedReferences) {
        BigDecimal gross = fixture.appointment().getPriceAmount();
        BigDecimal doctorNet = fixture.appointment().getDoctorNetAmount();
        BigDecimal commission = fixture.appointment().getCommissionAmount();
        assertEquals("APPROVED", scalarString("select status from payments where id=?", paymentId));
        assertMoney(gross.toPlainString(), scalarMoney("select captured_amount from payments where id=?", paymentId));
        assertTrue(expectedReferences.contains(scalarString("select gateway_reference from payments where id=?",
                paymentId)));
        assertEquals("PENDING", scalarString("select status from appointments where id=?",
                fixture.appointment().getId()));
        assertEquals(1L, scalar("select count(*) from payment_allocations where payment_id=? "
                + "and allocation_type='DOCTOR_EARNING'", paymentId));
        assertEquals(1L, scalar("select count(*) from payment_allocations where payment_id=? "
                + "and allocation_type='HAMYAR_COMMISSION'", paymentId));
        assertMoney(gross.toPlainString(), scalarMoney("select sum(amount) from payment_allocations "
                + "where payment_id=?", paymentId));
        assertMoney(doctorNet.toPlainString(), doctorBalance(fixture));
        assertMoney("0.00", doctorDebt(fixture));
        assertMoney(fixture.platformOpeningBalance().add(commission).toPlainString(),
                platformBalance());
        assertEquals(1L, scalar("select count(*) from doctor_financial_transactions where payment_id=? "
                + "and transaction_type='APPOINTMENT_EARNING'", paymentId));
        long expectedCommissionRows = commission.signum() > 0 ? 1L : 0L;
        assertEquals(expectedCommissionRows, scalar("select count(*) from platform_financial_transactions where payment_id=? "
                + "and transaction_type='APPOINTMENT_COMMISSION'", paymentId));
        assertMoney("0.00", walletBalance(fixture));
        assertEquals(0L, scalar("select count(*) from wallet_transactions where reference_type='APPOINTMENT_PAYMENT' "
                + "and reference_id=?", paymentId));
    }

    private OrderedRace runOrderedTransactions(Runnable firstOperation, Runnable secondOperation)
            throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch firstHoldingLocks = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        AtomicInteger firstPid = new AtomicInteger(-1);
        AtomicInteger secondPid = new AtomicInteger(-1);
        AtomicLong firstTransactionId = new AtomicLong(-1);
        AtomicLong secondTransactionId = new AtomicLong(-1);
        Future<Outcome> first = null;
        Future<Outcome> second = null;
        try {
            first = executor.submit(() -> {
                try {
                    new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                        firstPid.set(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                        firstTransactionId.set(jdbc.queryForObject("select txid_current()", Long.class));
                        try {
                            firstOperation.run();
                        } finally {
                            firstHoldingLocks.countDown();
                        }
                        await(releaseFirst);
                    });
                    return new Outcome(true, null);
                } catch (Throwable failure) {
                    firstHoldingLocks.countDown();
                    return new Outcome(false, failure);
                }
            });
            assertTrue(firstHoldingLocks.await(20, TimeUnit.SECONDS),
                    "first operation did not reach its lock-holding point");
            second = executor.submit(() -> {
                try {
                    return new TransactionTemplate(transactionManager).execute(status -> {
                        secondPid.set(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                        secondTransactionId.set(jdbc.queryForObject("select txid_current()", Long.class));
                        secondStarted.countDown();
                        secondOperation.run();
                        return new Outcome(true, null);
                    });
                } catch (Throwable failure) {
                    return new Outcome(false, failure);
                }
            });
            assertTrue(secondStarted.await(20, TimeUnit.SECONDS),
                    "second operation did not start an independent transaction");
            awaitBlockedOnQuery(secondPid.get(), "doctors");
            releaseFirst.countDown();
            Outcome firstOutcome = first.get(45, TimeUnit.SECONDS);
            Outcome secondOutcome = second.get(45, TimeUnit.SECONDS);
            return new OrderedRace(firstOutcome, secondOutcome, firstPid.get(), secondPid.get(),
                    firstTransactionId.get(), secondTransactionId.get());
        } finally {
            releaseFirst.countDown();
            if (first != null && !first.isDone()) {
                first.cancel(true);
            }
            if (second != null && !second.isDone()) {
                second.cancel(true);
            }
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS),
                    "ordered PostgreSQL race workers did not terminate");
        }
    }

    private static String validWithdrawalCard() {
        String prefix = "603799123456789";
        for (int digit = 0; digit <= 9; digit++) {
            String candidate = prefix + digit;
            if (passesWithdrawalLuhn(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to construct a valid test card");
    }

    private static boolean passesWithdrawalLuhn(String digits) {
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

    private static String validWithdrawalIban() {
        String body = "1234567890123456789012";
        String rearranged = body + "182700";
        int remainder = 0;
        for (int index = 0; index < rearranged.length(); index++) {
            remainder = (remainder * 10 + rearranged.charAt(index) - '0') % 97;
        }
        return "IR" + String.format("%02d", 98 - remainder) + body;
    }

    private Fixture fixture(BigDecimal price, BigDecimal initialWallet) {
        return fixture(price, initialWallet, BigDecimal.ZERO);
    }

    private Fixture fixture(BigDecimal price, BigDecimal initialWallet, BigDecimal commissionRate) {
        BigDecimal platformOpeningBalance = platformBalance();
        User admin = saveUser(RoleName.ADMIN, "admin");
        User patient = saveUser(RoleName.PATIENT, "patient");
        User doctorUser = saveUser(RoleName.DOCTOR, "doctor");
        Specialty specialty = specialties.saveAndFlush(new Specialty("PG test " + UUID.randomUUID()));
        Doctor doctor = new Doctor(doctorUser, specialty, "PG-LIC-" + UUID.randomUUID());
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        doctor.setVerifiedAt(Instant.now());
        doctor = doctors.saveAndFlush(doctor);
        DoctorFinancialAccount doctorAccount = doctorAccounts.saveAndFlush(new DoctorFinancialAccount(doctor));
        Wallet wallet = wallets.saveAndFlush(new Wallet(patient));
        if (initialWallet.signum() > 0) {
            walletService.credit(patient.getId(), initialWallet, "PG_TEST_TOP_UP", nextReferenceId(), "test seed");
            wallet = wallets.findByUserId(patient.getId()).orElseThrow();
        }
        Instant start = Instant.now().plusSeconds(30L * 24 * 60 * 60);
        AvailabilitySlot slot = new AvailabilitySlot(doctor, start,
                start.plusSeconds(1800), SlotSessionType.IN_PERSON);
        slot.setLocationAddress("PG integration test clinic");
        slot = slots.saveAndFlush(slot);
        Appointment appointment = new Appointment(patient, doctor, slot, slot.getStartAt(), slot.getEndAt(),
                ConsultationType.IN_PERSON);
        CommissionPolicy policy = ensureCommissionPolicy(admin, commissionRate);
        snapshotAppointment(appointment, price, policy);
        appointment = appointments.saveAndFlush(appointment);
        return new Fixture(admin, patient, doctor, doctorAccount, wallet, appointment,
                platformOpeningBalance);
    }

    private CommissionPolicy ensureCommissionPolicy(User admin, BigDecimal commissionRate) {
        var active = commissionPolicies.findFirstByActiveTrueOrderByVersionDesc();
        if (active.isPresent() && active.get().getRate().compareTo(commissionRate) == 0) {
            return active.get();
        }
        active.ifPresent(policy -> {
            policy.deactivate();
            commissionPolicies.saveAndFlush(policy);
        });
        long version = commissionPolicies.findLatestVersion() + 1;
        return commissionPolicies.saveAndFlush(new CommissionPolicy(version, commissionRate, admin));
    }

    private void snapshotAppointment(Appointment appointment, BigDecimal net, CommissionPolicy policy) {
        BigDecimal commission = net.multiply(policy.getRate())
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        appointment.snapshotFinancials(net.add(commission), net, commission, policy.getRate(), policy);
    }

    private void ensureCancellationPolicy(User admin) {
        if (cancellationPolicies.findFirstByActiveTrueOrderByVersionDesc().isPresent()) {
            return;
        }
        long version = cancellationPolicies.findLatestVersion() + 1;
        CancellationPolicy policy = cancellationPolicies.saveAndFlush(new CancellationPolicy(version,
                new BigDecimal("30.00"), new BigDecimal("70.00"), admin));
        cancellationRules.saveAll(List.of(
                new CancellationPolicyRule(policy, CancellationActor.PATIENT, 0, new BigDecimal("10.00")),
                new CancellationPolicyRule(policy, CancellationActor.DOCTOR, 0, new BigDecimal("10.00"))));
    }

    private User saveUser(RoleName roleName, String label) {
        var role = roles.findByName(roleName).orElseThrow();
        String email = label + "-" + UUID.randomUUID() + "@example.test";
        User user = new User(email, "test-hash", label, nextNationalId(), role);
        user.setPasswordChangedAt(Instant.now());
        return users.saveAndFlush(user);
    }

    private void setOpeningDebt(Fixture fixture, BigDecimal amount) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            DoctorFinancialAccount account = doctorAccounts.findByDoctorIdForUpdate(fixture.doctor().getId())
                    .orElseThrow();
            account.applyBalances(BigDecimal.ZERO, amount);
            doctorAccounts.save(account);
            doctorTransactions.saveAndFlush(new DoctorFinancialTransaction(account, null, null,
                    DoctorFinancialTransaction.Type.DEBT_CREATED, amount, BigDecimal.ZERO, amount,
                    "PG_OPENING_DEBT", nextReferenceId()));
        });
    }

    private void recordLegacyDebtRecovery(Fixture fixture, Long paymentId, BigDecimal amount) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            DoctorFinancialAccount account = doctorAccounts.findByDoctorIdForUpdate(fixture.doctor().getId())
                    .orElseThrow();
            BigDecimal available = account.getAvailableBalance().subtract(amount);
            account.applyBalances(available, account.getOutstandingDebt());
            doctorAccounts.save(account);
            Payment payment = payments.findById(paymentId).orElseThrow();
            doctorTransactions.saveAndFlush(new DoctorFinancialTransaction(account, payment,
                    fixture.appointment(), DoctorFinancialTransaction.Type.DEBT_REPAID, amount,
                    available, account.getOutstandingDebt(), "PAYMENT", paymentId, null));
            PlatformFinancialAccount platform = platformAccounts.findByIdForUpdate((short) 1).orElseThrow();
            BigDecimal after = platform.getBalance().add(amount);
            platform.applyBalance(after);
            platformAccounts.save(platform);
            platformTransactions.saveAndFlush(new PlatformFinancialTransaction(platform, payment,
                    fixture.appointment(), PlatformFinancialTransaction.Type.DOCTOR_CANCELLATION_PENALTY,
                    amount, after, "LEGACY_DEBT_COLLECTION", paymentId));
        });
    }

    private Long createGatewayFundedRefund(Fixture fixture) {
        ensureCancellationPolicy(fixture.admin());
        String authority = "PG-REFUND-" + UUID.randomUUID();
        when(paymentGateway.gatewayName()).thenReturn("MOCK");
        when(paymentGateway.initiate(any(Payment.class)))
                .thenReturn(new PaymentInitResult(authority, null, "http://mock.invalid/pay"));
        when(paymentGateway.verify(any(Payment.class), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "PG-CAPTURE-" + UUID.randomUUID(), "verified"));

        var initiated = paymentService.initiateAppointment(fixture.patient().getId(),
                fixture.appointment().getId());
        Payment payment = payments.findById(initiated.paymentId()).orElseThrow();
        assertTrue(paymentService.processCallback(initiated.paymentId(),
                Map.of("authority", payment.getAuthority(), "success", "true")).accepted());
        cancelAsPatient(fixture);
        return scalar("select id from refund_transactions where payment_id=?", initiated.paymentId());
    }

    private void cancelAsPatient(Fixture fixture) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Appointment appointment = appointments.findByIdForUpdate(fixture.appointment().getId()).orElseThrow();
            if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
                throw ConflictException.invalidState("already cancelled");
            }
            appointment.setStatus(AppointmentStatus.CANCELLED);
            appointment.setCancelledAt(Instant.now());
            appointment.setCancelledBy(fixture.patient());
            appointment.setCancellationReason("PG concurrent cancellation");
            cancellationFinancialService.recordCancellation(appointment, CancellationActor.PATIENT,
                    fixture.patient(), "PG concurrent cancellation", Instant.now());
        });
    }

    private void cancelAsSystem(Fixture fixture) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Appointment appointment = appointments.findByIdForUpdate(fixture.appointment().getId()).orElseThrow();
            appointment.setStatus(AppointmentStatus.CANCELLED);
            appointment.setCancelledAt(Instant.now());
            appointment.setCancellationReason("PG system refund");
            cancellationFinancialService.recordCancellation(appointment, CancellationActor.SYSTEM,
                    null, "PG system refund", Instant.now());
        });
    }

    private RaceResult race(Runnable work) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CyclicBarrier barrier = new CyclicBarrier(2);
        Set<Integer> connectionIds = ConcurrentHashMap.newKeySet();
        Set<Long> transactionIds = ConcurrentHashMap.newKeySet();
        List<Future<Outcome>> futures = new ArrayList<>();
        Callable<Outcome> task = () -> {
            try {
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    jdbc.queryForObject("select pg_backend_pid()", Integer.class, new Object[0]);
                    Integer pid = jdbc.queryForObject("select pg_backend_pid()", Integer.class);
                    Long xid = jdbc.queryForObject("select txid_current()", Long.class);
                    connectionIds.add(pid);
                    transactionIds.add(xid);
                    ready.countDown();
                    await(start);
                    await(barrier);
                    work.run();
                });
                return new Outcome(true, null);
            } catch (Throwable failure) {
                return new Outcome(false, failure);
            }
        };
        futures.add(executor.submit(task));
        futures.add(executor.submit(task));
        try {
            assertTrue(ready.await(20, TimeUnit.SECONDS), "workers did not open independent transactions");
            start.countDown();
            Outcome first = futures.get(0).get(45, TimeUnit.SECONDS);
            Outcome second = futures.get(1).get(45, TimeUnit.SECONDS);
            return new RaceResult(List.of(first, second), Set.copyOf(connectionIds), Set.copyOf(transactionIds));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS), "race workers did not terminate");
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException("race start barrier timed out");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private static void await(CyclicBarrier barrier) {
        try {
            barrier.await(20, TimeUnit.SECONDS);
        } catch (Exception exception) {
            throw new IllegalStateException("workers did not rendezvous", exception);
        }
    }

    private static void assertIndependentTransactions(RaceResult race) {
        assertEquals(2, race.connectionIds().size(), "must use two PostgreSQL backend connections");
        assertEquals(2, race.transactionIds().size(), "must use two PostgreSQL transactions");
    }

    private BigDecimal walletBalance(Fixture fixture) {
        return scalarMoney("select balance from wallets where id=?", fixture.wallet().getId());
    }

    private BigDecimal doctorBalance(Fixture fixture) {
        return scalarMoney("select available_balance from doctor_financial_accounts where doctor_id=?",
                fixture.doctor().getId());
    }

    private BigDecimal doctorDebt(Fixture fixture) {
        return scalarMoney("select outstanding_debt from doctor_financial_accounts where doctor_id=?",
                fixture.doctor().getId());
    }

    private BigDecimal platformBalance() {
        return scalarMoney("select balance from platform_financial_accounts where id=1");
    }

    private Long paymentId(Fixture fixture) {
        return jdbc.queryForObject("select id from payments where appointment_id=? and purpose='APPOINTMENT'",
                Long.class, fixture.appointment().getId());
    }

    private Long allocationId(Long paymentId, String type) {
        return jdbc.queryForObject("select id from payment_allocations where payment_id=? and allocation_type=?",
                Long.class, paymentId, type);
    }

    private BigDecimal allocationAmount(Long paymentId, String type) {
        return scalarMoney("select amount from payment_allocations where payment_id=? and allocation_type=?",
                paymentId, type);
    }

    private BigDecimal scalarMoney(String sql, Object... parameters) {
        return jdbc.queryForObject(sql, BigDecimal.class, parameters);
    }

    private Long scalar(String sql, Object... parameters) {
        return jdbc.queryForObject(sql, Long.class, parameters);
    }

    private String scalarString(String sql, Object... parameters) {
        return jdbc.queryForObject(sql, String.class, parameters);
    }

    private long countByEmail(String table, String email) {
        return scalar("select count(*) from " + table + " where email=?", email);
    }

    private long countRelatedByEmail(String table, String ownerColumn, String email) {
        String ownerTable = table.equals("doctors") ? table : table;
        String sql = "select count(*) from " + table + " x join users u on u.id=x." + ownerColumn
                + " where u.email=?";
        return scalar(sql, email);
    }

    private long countDoctorAccountsByEmail(String email) {
        return scalar("select count(*) from doctor_financial_accounts a join doctors d on d.id=a.doctor_id "
                + "join users u on u.id=d.user_id where u.email=?", email);
    }

    private Long userId(String email) {
        return jdbc.queryForObject("select id from users where email=?", Long.class, email);
    }

    private String nextNationalId() {
        String candidate;
        do {
            candidate = Long.toString(ThreadLocalRandom.current().nextLong(1_000_000_000L,
                    10_000_000_000L));
        } while (users.existsByNationalId(candidate));
        return candidate;
    }

    private static long nextReferenceId() {
        long candidate;
        do {
            candidate = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        } while (candidate == 0);
        return candidate;
    }

    private DoctorRegisterRequest doctorRequest(String email) {
        return new DoctorRegisterRequest(email, "Secret1234", "Doctor", nextNationalId(),
                "09120000000", LocalDate.of(1980, 1, 1), 1, "PG-REG-" + UUID.randomUUID(),
                null, null, null, null, null, "test-token");
    }

    private void installWalletFailureTrigger(String email) {
        jdbc.execute("DROP TRIGGER IF EXISTS test_fail_wallet_insert ON wallets");
        jdbc.execute("CREATE OR REPLACE FUNCTION test_reject_wallet_provisioning() RETURNS trigger "
                + "LANGUAGE plpgsql AS $$ BEGIN IF EXISTS (SELECT 1 FROM users WHERE id=NEW.user_id "
                + "AND email='" + email + "') THEN RAISE EXCEPTION 'injected wallet provisioning failure'; "
                + "END IF; RETURN NEW; END; $$");
        jdbc.execute("CREATE TRIGGER test_fail_wallet_insert BEFORE INSERT ON wallets FOR EACH ROW "
                + "EXECUTE FUNCTION test_reject_wallet_provisioning()");
    }

    private void installDoctorAccountFailureTrigger(String email) {
        jdbc.execute("DROP TRIGGER IF EXISTS test_fail_doctor_account_insert ON doctor_financial_accounts");
        jdbc.execute("CREATE OR REPLACE FUNCTION test_reject_doctor_account_provisioning() RETURNS trigger "
                + "LANGUAGE plpgsql AS $$ BEGIN IF EXISTS (SELECT 1 FROM doctors d JOIN users u ON u.id=d.user_id "
                + "WHERE d.id=NEW.doctor_id AND u.email='" + email + "') THEN "
                + "RAISE EXCEPTION 'injected doctor account provisioning failure'; END IF; "
                + "RETURN NEW; END; $$");
        jdbc.execute("CREATE TRIGGER test_fail_doctor_account_insert BEFORE INSERT ON doctor_financial_accounts "
                + "FOR EACH ROW EXECUTE FUNCTION test_reject_doctor_account_provisioning()");
    }

    private void removeTrigger(String trigger, String function) {
        if (trigger.equals("test_fail_wallet_insert")) {
            jdbc.execute("DROP TRIGGER IF EXISTS " + trigger + " ON wallets");
        } else {
            jdbc.execute("DROP TRIGGER IF EXISTS " + trigger + " ON doctor_financial_accounts");
        }
        jdbc.execute("DROP FUNCTION IF EXISTS " + function + "()");
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null ? fallback : value;
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "expected " + expected + " but was " + actual);
    }

    private record Fixture(User admin, User patient, Doctor doctor, DoctorFinancialAccount account,
                           Wallet wallet, Appointment appointment, BigDecimal platformOpeningBalance) { }
    private record InitiatedAppointmentPayment(Long paymentId, String authority) { }
    private record WalletAppointment(User patient, Wallet wallet, Appointment appointment) { }
    private record Outcome(boolean succeeded, Throwable failure) { }
    private record RaceResult(List<Outcome> outcomes, Set<Integer> connectionIds,
                              Set<Long> transactionIds) { }
    private record OrderedRace(Outcome first, Outcome second, int firstPid, int secondPid,
                               long firstTransactionId, long secondTransactionId) { }
}

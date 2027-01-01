package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.payment.domain.AppointmentCancellation;
import ir.ArkByte.hamyar.payment.domain.CancellationActor;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.payment.service.FinancialQueryService;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import jakarta.persistence.EntityManager;

/**
 * Financial overview calculations over real H2 tables: successful appointment captures,
 * completed refunds, signed platform ledger revenue, stored platform balance and date bounds.
 */
@DataJpaTest
class PlatformFinancialOverviewTest {

    private static final Instant DAY = Instant.parse("2027-01-10T09:00:00Z");
    private static final Instant WINDOW_START = DAY;
    private static final Instant WINDOW_END = DAY.plusSeconds(2 * 86400);

    @Autowired private EntityManager entityManager;
    @Autowired private UserRepository users;
    @Autowired private DoctorRepository doctors;
    @Autowired private DoctorFinancialAccountRepository doctorAccounts;
    @Autowired private DoctorFinancialTransactionRepository doctorTransactions;
    @Autowired private PlatformFinancialAccountRepository platformAccounts;
    @Autowired private PlatformFinancialTransactionRepository platformTransactions;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private RefundTransactionRepository refundRepository;

    private FinancialQueryService service;
    private Long adminId;
    private Long patientId;
    private Long doctorUserId;

    @BeforeEach
    void seed() {
        service = new FinancialQueryService(users, doctors, doctorAccounts, doctorTransactions,
                platformAccounts, platformTransactions, paymentRepository, refundRepository);

        entityManager.createNativeQuery("""
                insert into platform_financial_accounts
                    (id, name, balance, currency, created_at, updated_at)
                values (1, 'HAMYAR', 123456.78, 'IRT', current_timestamp, current_timestamp)
                """).executeUpdate();
        PlatformFinancialAccount platform = entityManager.find(PlatformFinancialAccount.class, (short) 1);

        Role patientRole = new Role((short) 1, RoleName.PATIENT);
        Role doctorRole = new Role((short) 2, RoleName.DOCTOR);
        Role adminRole = new Role((short) 3, RoleName.ADMIN);
        entityManager.persist(patientRole);
        entityManager.persist(doctorRole);
        entityManager.persist(adminRole);

        User patient = user("overview-patient@example.com", "0000000301", "سارا محمدی", patientRole);
        User doctorUser = user("overview-doctor@example.com", "0000000302",
                "دکتر مریم احمدی", doctorRole);
        User admin = user("overview-admin@example.com", "0000000303", "مدیر مالی", adminRole);
        patientId = patient.getId();
        doctorUserId = doctorUser.getId();
        adminId = admin.getId();

        Specialty specialty = new Specialty("قلب");
        entityManager.persist(specialty);
        Doctor doctor = new Doctor(doctorUser, specialty, "LIC-OVERVIEW-1");
        entityManager.persist(doctor);
        AvailabilitySlot slot = new AvailabilitySlot(doctor, DAY, DAY.plusSeconds(1800),
                SlotSessionType.VIRTUAL);
        slot.setMeetingUrl("https://meet.jit.si/hamyar-overview");
        entityManager.persist(slot);
        Appointment appointment = new Appointment(patient, doctor, slot, DAY,
                DAY.plusSeconds(1800), ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        entityManager.persist(appointment);

        Payment inWindow = appointmentPayment(patient, "400000.00", "IN-WINDOW", DAY);
        inWindow.approve(null, "REF-IN-WINDOW", DAY);
        entityManager.persist(inWindow);

        Payment partiallyRefunded = appointmentPayment(patient, "500000.00",
                "PARTIAL-REFUND", DAY.plusSeconds(86400));
        partiallyRefunded.approve(null, "REF-PARTIAL", DAY.plusSeconds(86400));
        partiallyRefunded.reserveRefund(new BigDecimal("100000.00"));
        partiallyRefunded.completeRefund(new BigDecimal("100000.00"));
        entityManager.persist(partiallyRefunded);

        Payment beforeWindow = appointmentPayment(patient, "300000.00", "BEFORE", DAY.minusSeconds(86400));
        beforeWindow.approve(null, "REF-BEFORE", DAY.minusSeconds(86400));
        entityManager.persist(beforeWindow);

        Payment afterWindow = appointmentPayment(patient, "200000.00", "AFTER", DAY.plusSeconds(10 * 86400));
        afterWindow.approve(null, "REF-AFTER", DAY.plusSeconds(10 * 86400));
        entityManager.persist(afterWindow);

        Payment pending = appointmentPayment(patient, "999999.00", "PENDING", null);
        entityManager.persist(pending);

        Payment rejected = appointmentPayment(patient, "888888.00", "REJECTED", null);
        rejected.reject("failed");
        entityManager.persist(rejected);

        Payment expired = appointmentPayment(patient, "777777.00", "EXPIRED", null);
        expired.expire();
        entityManager.persist(expired);

        Payment walletTopUp = new Payment(patient, new BigDecimal("700000.00"), "top-up", "MOCK");
        walletTopUp.approve(null, "REF-TOPUP", DAY);
        entityManager.persist(walletTopUp);

        AppointmentCancellation cancellation = new AppointmentCancellation(appointment, inWindow,
                CancellationActor.PATIENT, patient, null, 60, new BigDecimal("10.00"),
                new BigDecimal("100.00"), null, BigDecimal.ZERO, new BigDecimal("30.00"),
                new BigDecimal("70.00"), new BigDecimal("30.00"), new BigDecimal("70.00"),
                new BigDecimal("100000.00"), "test", null, null, null);
        entityManager.persist(cancellation);

        entityManager.persist(refund(inWindow, cancellation, "100000.00",
                RefundStatus.SUCCEEDED, DAY.plusSeconds(3600), "REFUND-1"));
        entityManager.persist(refund(inWindow, cancellation, "25000.00",
                RefundStatus.SUCCEEDED, DAY.plusSeconds(86400), "REFUND-2"));
        entityManager.persist(refund(inWindow, cancellation, "50000.00",
                RefundStatus.PENDING, null, "REFUND-3"));
        entityManager.persist(refund(inWindow, cancellation, "40000.00",
                RefundStatus.PROCESSING, null, "REFUND-4"));
        entityManager.persist(refund(inWindow, cancellation, "30000.00",
                RefundStatus.FAILED, null, "REFUND-5"));
        entityManager.persist(refund(inWindow, cancellation, "20000.00",
                RefundStatus.EXHAUSTED, DAY.plusSeconds(7200), "REFUND-6"));
        entityManager.persist(refund(inWindow, cancellation, "70000.00",
                RefundStatus.SUCCEEDED, DAY.minusSeconds(86400), "REFUND-7"));
        entityManager.persist(refund(inWindow, cancellation, "80000.00",
                RefundStatus.SUCCEEDED, DAY.plusSeconds(10 * 86400), "REFUND-8"));

        PlatformFinancialTransaction commission = platformTx(platform, inWindow,
                PlatformFinancialTransaction.Type.APPOINTMENT_COMMISSION, "40000.00", 1L);
        PlatformFinancialTransaction cancellationPenalty = platformTx(platform, inWindow,
                PlatformFinancialTransaction.Type.CANCELLATION_PENALTY, "5000.00", 2L);
        PlatformFinancialTransaction doctorPenalty = platformTx(platform, inWindow,
                PlatformFinancialTransaction.Type.DOCTOR_CANCELLATION_PENALTY, "3000.00", 3L);
        PlatformFinancialTransaction commissionReversal = platformTx(platform, inWindow,
                PlatformFinancialTransaction.Type.COMMISSION_REVERSAL, "10000.00", 4L);
        PlatformFinancialTransaction refundReversal = platformTx(platform, inWindow,
                PlatformFinancialTransaction.Type.REFUND_REVERSAL, "2000.00", 5L);
        PlatformFinancialTransaction beforeLedger = platformTx(platform, inWindow,
                PlatformFinancialTransaction.Type.APPOINTMENT_COMMISSION, "9999.00", 6L);
        PlatformFinancialTransaction afterLedger = platformTx(platform, inWindow,
                PlatformFinancialTransaction.Type.APPOINTMENT_COMMISSION, "8888.00", 7L);

        entityManager.flush();
        updatePlatformCreatedAt(commission.getId(), DAY);
        updatePlatformCreatedAt(cancellationPenalty.getId(), DAY.plusSeconds(3600));
        updatePlatformCreatedAt(doctorPenalty.getId(), DAY.plusSeconds(7200));
        updatePlatformCreatedAt(commissionReversal.getId(), DAY.plusSeconds(86400));
        updatePlatformCreatedAt(refundReversal.getId(), DAY.plusSeconds(90000));
        updatePlatformCreatedAt(beforeLedger.getId(), DAY.minusSeconds(86400));
        updatePlatformCreatedAt(afterLedger.getId(), DAY.plusSeconds(10 * 86400));
        entityManager.clear();
    }

    @Test
    @DisplayName("window metrics include only successful appointment captures and completed refunds")
    void windowMetricsUseOnlyReliableCompletedRecords() {
        var result = service.platformSummary(adminId, WINDOW_START, WINDOW_END);

        assertAmount("123456.78", result.balance());
        assertAmount("900000.00", result.successfulIncomingPayments());
        assertAmount("125000.00", result.totalRefunds());
        assertAmount("36000.00", result.netPlatformRevenue());
        assertEquals("IRT", result.currency());
        assertEquals("SIMULATED", result.executionMode());
    }

    @Test
    @DisplayName("empty range returns zero period indicators but keeps current platform balance")
    void emptyWindowReturnsZeroIndicatorsAndCurrentBalance() {
        Instant empty = DAY.plusSeconds(30 * 86400);
        var result = service.platformSummary(adminId, empty, empty.plusSeconds(3600));

        assertAmount("123456.78", result.balance());
        assertAmount("0.00", result.successfulIncomingPayments());
        assertAmount("0.00", result.totalRefunds());
        assertAmount("0.00", result.netPlatformRevenue());
    }

    @Test
    @DisplayName("unbounded summary aggregates all persisted records")
    void unboundedSummaryAggregatesAllRecords() {
        var result = service.platformSummary(adminId, null, null);

        assertAmount("1400000.00", result.successfulIncomingPayments());
        assertAmount("275000.00", result.totalRefunds());
        assertAmount("54887.00", result.netPlatformRevenue());
    }

    @Test
    @DisplayName("platform ledger can be bounded to the same period")
    void platformLedgerRespectsDateWindow() {
        var page = service.platformLedger(adminId, WINDOW_START, WINDOW_END,
                PageRequest.of(0, 20, Sort.by(Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id"))));

        assertEquals(5, page.totalElements());
        assertEquals("REFUND_REVERSAL", page.content().getFirst().transactionType());
        assertEquals("APPOINTMENT_COMMISSION", page.content().getLast().transactionType());
    }

    @Test
    @DisplayName("only ADMIN can read platform overview and ledger")
    void onlyAdminCanReadOverview() {
        assertThrows(ForbiddenOperationException.class,
                () -> service.platformSummary(patientId, WINDOW_START, WINDOW_END));
        assertThrows(ForbiddenOperationException.class,
                () -> service.platformSummary(doctorUserId, WINDOW_START, WINDOW_END));
        assertThrows(ForbiddenOperationException.class,
                () -> service.platformLedger(patientId, WINDOW_START, WINDOW_END,
                        PageRequest.of(0, 20)));
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "expected " + expected + " but was " + actual);
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$hash", fullName, nationalId, role);
        user.setPhone("0912" + nationalId.substring(4));
        user.setPasswordChangedAt(DAY);
        entityManager.persist(user);
        return user;
    }

    private Payment appointmentPayment(User patient, String amount, String description,
                                       Instant paidAt) {
        Payment payment = new Payment(patient, new BigDecimal(amount), description, "MOCK",
                null, null, null, null, null, null);
        payment.applyGatewayInit("AUTH-" + description, "REF-" + description,
                "http://localhost/callback");
        if (paidAt != null) {
            payment.approve(null, "REF-" + description, paidAt);
        }
        return payment;
    }

    private RefundTransaction refund(Payment payment, AppointmentCancellation cancellation,
                                     String amount, RefundStatus status, Instant completedAt,
                                     String key) {
        RefundTransaction refund = new RefundTransaction(payment, cancellation,
                new BigDecimal(amount), key, DAY);
        switch (status) {
            case SUCCEEDED -> refund.markSucceeded("GW-" + key, completedAt);
            case PROCESSING -> refund.markProcessing(DAY, UUID.randomUUID());
            case FAILED -> refund.markFailed("REFUND_FAILED", "failed", DAY.plusSeconds(3600));
            case EXHAUSTED -> refund.markExhausted("REFUND_EXHAUSTED", "exhausted", completedAt);
            case PENDING -> { }
        }
        return refund;
    }

    private PlatformFinancialTransaction platformTx(PlatformFinancialAccount platform,
                                                    Payment payment,
                                                    PlatformFinancialTransaction.Type type,
                                                    String amount, Long referenceId) {
        PlatformFinancialTransaction transaction = new PlatformFinancialTransaction(
                platform, payment, null, type, new BigDecimal(amount),
                new BigDecimal("100000.00"), "TEST", referenceId);
        entityManager.persist(transaction);
        return transaction;
    }

    private void updatePlatformCreatedAt(Long id, Instant createdAt) {
        entityManager.createQuery(
                        "update PlatformFinancialTransaction t set t.createdAt = :createdAt where t.id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", id)
                .executeUpdate();
    }
}

package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.Doctor;

import ir.ArkByte.hamyar.payment.domain.AppointmentCancellation;
import ir.ArkByte.hamyar.payment.domain.CancellationActor;
import ir.ArkByte.hamyar.payment.domain.CancellationPolicy;
import ir.ArkByte.hamyar.payment.domain.CancellationPolicyRule;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.repository.AppointmentCancellationRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialLedgerService;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialService;
import ir.ArkByte.hamyar.payment.service.CancellationPolicyService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import ir.ArkByte.hamyar.audit.service.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CancellationFinancialServiceWalletRefundTest {

    private static final Instant NOW = Instant.parse("2026-12-13T12:00:00Z");
    private static final long PAYMENT_ID = 501L;
    private static final long APPOINTMENT_ID = 601L;
    private static final long CANCELLATION_ID = 701L;
    private static final long REFUND_ID = 801L;

    private final AppointmentCancellationRepository cancellations = mock(AppointmentCancellationRepository.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final RefundTransactionRepository refunds = mock(RefundTransactionRepository.class);
    private final CancellationPolicyService policies = mock(CancellationPolicyService.class);
    private final CancellationFinancialLedgerService ledgers = mock(CancellationFinancialLedgerService.class);
    private final AuditService audit = mock(AuditService.class);
    private final WalletService wallets = mock(WalletService.class);

    private User patient;
    private User doctorUser;
    private Appointment appointment;
    private Payment payment;
    private CancellationPolicy policy;
    private CancellationPolicyRule patientRule;
    private CancellationFinancialService service;

    @BeforeEach
    void setUp() {
        patient = TestFixtures.user(11L, RoleName.PATIENT);
        doctorUser = TestFixtures.user(22L, RoleName.DOCTOR);
        Doctor doctor = TestFixtures.doctor(33L, doctorUser, TestFixtures.specialty(3, "Cardiology"));
        appointment = TestFixtures.appointment(APPOINTMENT_ID, patient, doctor,
                TestFixtures.slot(44L, doctor), null);
        CommissionPolicy commission = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        payment = new Payment(patient, new BigDecimal("550000.00"), "Wallet appointment payment",
                "INTERNAL_WALLET", appointment, doctor, commission, new BigDecimal("10.00"),
                new BigDecimal("500000.00"), new BigDecimal("50000.00"), PaymentFundingSource.WALLET);
        TestFixtures.setField(payment, "id", PAYMENT_ID);
        payment.approve(null, null, NOW);
        policy = new CancellationPolicy(1L, new BigDecimal("30.00"), new BigDecimal("70.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        patientRule = new CancellationPolicyRule(policy, CancellationActor.PATIENT, 0,
                new BigDecimal("10.00"));
        service = new CancellationFinancialService(cancellations, payments, refunds, policies,
                ledgers, audit, wallets);

        when(cancellations.existsByAppointmentId(APPOINTMENT_ID)).thenReturn(false);
        when(payments.findAppointmentPaymentsForUpdate(eq(APPOINTMENT_ID),
                eq(ir.ArkByte.hamyar.payment.domain.PaymentPurpose.APPOINTMENT), anyCollection()))
                .thenReturn(List.of(payment));
        when(policies.activePolicy()).thenReturn(Optional.of(policy));
        when(policies.selectedRule(eq(policy), any(CancellationActor.class), anyLong()))
                .thenReturn(Optional.of(patientRule));
        when(cancellations.saveAndFlush(any(AppointmentCancellation.class))).thenAnswer(invocation -> {
            AppointmentCancellation cancellation = invocation.getArgument(0);
            TestFixtures.setField(cancellation, "id", CANCELLATION_ID);
            return cancellation;
        });
        when(refunds.saveAndFlush(any(RefundTransaction.class))).thenAnswer(invocation -> {
            RefundTransaction refund = invocation.getArgument(0);
            TestFixtures.setField(refund, "id", REFUND_ID);
            return refund;
        });
    }

    @Test
    void patientPenaltyCreditsOnlyThePolicyRefundToTheSameWalletAndCompletesInternalRefund() {
        var cancellation = service.recordCancellation(appointment, CancellationActor.PATIENT,
                patient, "patient request", NOW);

        assertEquals(new BigDecimal("55000.00"), cancellation.getPatientPenaltyAmount());
        assertEquals(new BigDecimal("16500.00"), cancellation.getHamyarPenaltyAmount());
        assertEquals(new BigDecimal("38500.00"), cancellation.getDoctorPenaltyShareAmount());
        assertEquals(new BigDecimal("495000.00"), cancellation.getRefundableAmount());
        assertEquals(new BigDecimal("495000.00"), payment.getAmountRefunded());
        assertEquals(BigDecimal.ZERO.setScale(2), payment.getRefundReservedAmount());
        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, payment.getStatus());

        var refundCaptor = org.mockito.ArgumentCaptor.forClass(RefundTransaction.class);
        verify(refunds).saveAndFlush(refundCaptor.capture());
        RefundTransaction refund = refundCaptor.getValue();
        assertEquals(new BigDecimal("495000.00"), refund.getAmount());
        assertEquals("WALLET", refund.getExecutionMode());
        assertEquals(RefundStatus.SUCCEEDED, refund.getStatus());
        assertEquals(NOW, refund.getCompletedAt());
        verify(wallets).credit(11L, new BigDecimal("495000.00"), "APPOINTMENT_REFUND", REFUND_ID,
                "Wallet refund for cancelled appointment " + APPOINTMENT_ID);
        verify(ledgers).finalizeRefund(payment, cancellation, REFUND_ID);
        verify(ledgers).assessDoctorCancellationPenalty(cancellation);
    }

    @Test
    void systemCancellationReturnsTheFullCapturedRemainderWithoutPolicyPenalty() {
        var cancellation = service.recordCancellation(appointment, CancellationActor.SYSTEM, null,
                "platform cancellation", NOW);

        assertEquals(BigDecimal.ZERO.setScale(2), cancellation.getPatientPenaltyAmount());
        assertEquals(new BigDecimal("550000.00"), cancellation.getRefundableAmount());
        assertEquals(new BigDecimal("550000.00"), payment.getAmountRefunded());
        verify(wallets).credit(eq(11L), eq(new BigDecimal("550000.00")),
                eq("APPOINTMENT_REFUND"), eq(REFUND_ID), any());
        verify(policies, never()).activePolicy();
    }

    @Test
    void adminPlatformCancellationRecordsTheAdminActorAndReason() {
        User admin = TestFixtures.user(99L, RoleName.ADMIN);

        var cancellation = service.recordCancellation(appointment, CancellationActor.SYSTEM,
                admin, "platform cancellation", NOW);

        assertEquals(CancellationActor.SYSTEM, cancellation.getActorType());
        assertEquals(admin, cancellation.getActorUser());
        assertEquals("platform cancellation", cancellation.getReason());
        assertEquals(BigDecimal.ZERO.setScale(2), cancellation.getPatientPenaltyAmount());
        assertEquals(new BigDecimal("550000.00"), cancellation.getRefundableAmount());
        verify(policies, never()).activePolicy();
        verify(wallets).credit(eq(11L), eq(new BigDecimal("550000.00")),
                eq("APPOINTMENT_REFUND"), eq(REFUND_ID), any());
        verify(audit).recordActor(99L);
    }

    @Test
    void doctorCancellationRefundsThePatientFullyAndAssessesDoctorPenaltySeparately() {
        when(policies.selectedRule(eq(policy), eq(CancellationActor.DOCTOR), anyLong()))
                .thenReturn(Optional.of(new CancellationPolicyRule(policy, CancellationActor.DOCTOR,
                        0, new BigDecimal("10.00"))));

        var cancellation = service.recordCancellation(appointment, CancellationActor.DOCTOR,
                doctorUser, "doctor cancellation", NOW);

        assertEquals(BigDecimal.ZERO.setScale(2), cancellation.getPatientPenaltyAmount());
        assertEquals(new BigDecimal("550000.00"), cancellation.getRefundableAmount());
        assertEquals(new BigDecimal("55000.00"), cancellation.getDoctorPenaltyAmount());
        verify(wallets).credit(eq(11L), eq(new BigDecimal("550000.00")),
                eq("APPOINTMENT_REFUND"), eq(REFUND_ID), any());
    }

    @Test
    void unpaidCancellationCreatesNoRefundAndNoWalletCredit() {
        payment = new Payment(patient, new BigDecimal("550000.00"), "Pending wallet payment",
                "INTERNAL_WALLET", appointment, appointment.getDoctor(),
                new CommissionPolicy(1L, new BigDecimal("10.00"), TestFixtures.user(99L, RoleName.ADMIN)),
                new BigDecimal("10.00"), new BigDecimal("500000.00"), new BigDecimal("50000.00"),
                PaymentFundingSource.WALLET);
        TestFixtures.setField(payment, "id", PAYMENT_ID);
        when(payments.findAppointmentPaymentsForUpdate(eq(APPOINTMENT_ID),
                eq(ir.ArkByte.hamyar.payment.domain.PaymentPurpose.APPOINTMENT), anyCollection()))
                .thenReturn(List.of(payment));

        var cancellation = service.recordCancellation(appointment, CancellationActor.PATIENT,
                patient, "cancel before capture", NOW);

        assertEquals(BigDecimal.ZERO.setScale(2), cancellation.getRefundableAmount());
        verify(refunds, never()).saveAndFlush(any());
        verify(wallets, never()).credit(any(), any(), any(), any(), any());
    }

    @Test
    void gatewayFundedCancellationStillQueuesTheSimulatedGatewayRefund() {
        CommissionPolicy commission = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        payment = new Payment(patient, new BigDecimal("550000.00"), "Gateway appointment payment",
                "MOCK", appointment, appointment.getDoctor(), commission, new BigDecimal("10.00"),
                new BigDecimal("500000.00"), new BigDecimal("50000.00"));
        TestFixtures.setField(payment, "id", PAYMENT_ID);
        payment.approve(null, "mock-capture", NOW);
        when(payments.findAppointmentPaymentsForUpdate(eq(APPOINTMENT_ID),
                eq(ir.ArkByte.hamyar.payment.domain.PaymentPurpose.APPOINTMENT), anyCollection()))
                .thenReturn(List.of(payment));

        service.recordCancellation(appointment, CancellationActor.PATIENT,
                patient, "patient request", NOW);

        var refundCaptor = org.mockito.ArgumentCaptor.forClass(RefundTransaction.class);
        verify(refunds).saveAndFlush(refundCaptor.capture());
        assertEquals("SIMULATED", refundCaptor.getValue().getExecutionMode());
        assertEquals(RefundStatus.PENDING, refundCaptor.getValue().getStatus());
        assertEquals(new BigDecimal("495000.00"), payment.getRefundReservedAmount());
        assertEquals(BigDecimal.ZERO.setScale(2), payment.getAmountRefunded());
        verify(wallets, never()).credit(any(), any(), any(), any(), any());
        verify(ledgers, never()).finalizeRefund(any(), any(), any());
    }

    @Test
    void duplicateCancellationCannotCreateASecondWalletCredit() {
        when(cancellations.existsByAppointmentId(APPOINTMENT_ID)).thenReturn(true);

        assertThrows(ir.ArkByte.hamyar.common.exception.ConflictException.class,
                () -> service.recordCancellation(appointment, CancellationActor.PATIENT,
                        patient, "duplicate", NOW));

        verify(refunds, never()).saveAndFlush(any());
        verify(wallets, never()).credit(any(), any(), any(), any(), any());
    }
}

package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.payment.service.PatientTransactionHistoryService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

class PatientTransactionHistoryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
    private static final long PATIENT_ID = 7L;
    private static final long PAYMENT_ID = 51L;
    private static final long APPOINTMENT_ID = 61L;
    private static final long REFUND_ID = 71L;

    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final RefundTransactionRepository refunds = mock(RefundTransactionRepository.class);
    private final PatientTransactionHistoryService service =
            new PatientTransactionHistoryService(payments, refunds);

    private User patient;
    private Doctor doctor;
    private Appointment appointment;
    private Payment payment;

    @BeforeEach
    void setUp() {
        patient = TestFixtures.user(PATIENT_ID, RoleName.PATIENT);
        doctor = TestFixtures.doctor(20L, TestFixtures.user(2L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "General"));
        appointment = TestFixtures.appointment(APPOINTMENT_ID, patient, doctor,
                TestFixtures.slot(30L, doctor), null);
        payment = new Payment(patient, new BigDecimal("28000.00"), "Appointment payment", "MOCK",
                appointment, doctor,
                new ir.ArkByte.hamyar.payment.domain.CommissionPolicy(1L,
                        new BigDecimal("12.00"), TestFixtures.user(99L, RoleName.ADMIN)),
                new BigDecimal("12.00"), new BigDecimal("25000.00"), new BigDecimal("3000.00"),
                PaymentFundingSource.WALLET);
        TestFixtures.setField(payment, "id", PAYMENT_ID);
        TestFixtures.setField(payment, "createdAt", NOW);
        payment.approve(null, null, NOW);
    }

    private RefundTransaction refund(String amount, RefundStatus status, String executionMode) {
        AppointmentCancellation cancellation = mock(AppointmentCancellation.class);
        when(cancellation.getAppointment()).thenReturn(appointment);
        when(cancellation.getPatientPenaltyAmount()).thenReturn(new BigDecimal("2800.00"));
        RefundTransaction refund = mock(RefundTransaction.class);
        when(refund.getId()).thenReturn(REFUND_ID);
        when(refund.getPayment()).thenReturn(payment);
        when(refund.getCancellation()).thenReturn(cancellation);
        when(refund.getAmount()).thenReturn(new BigDecimal(amount));
        when(refund.getCurrency()).thenReturn("IRT");
        when(refund.getStatus()).thenReturn(status);
        when(refund.getExecutionMode()).thenReturn(executionMode);
        when(refund.getCreatedAt()).thenReturn(NOW.plusSeconds(60));
        when(refund.getCompletedAt()).thenReturn(status == RefundStatus.SUCCEEDED
                ? NOW.plusSeconds(90) : null);
        return refund;
    }

    private void stubEmptyRefunds(Payment... entries) {
        when(payments.findByUserIdAndPurpose(eq(PATIENT_ID), eq(PaymentPurpose.APPOINTMENT), any()))
                .thenReturn(new PageImpl<>(List.of(entries)));
        when(payments.countByUserIdAndPurpose(PATIENT_ID, PaymentPurpose.APPOINTMENT))
                .thenReturn((long) entries.length);
    }

    @Test
    void partialWalletRefundShowsGrossPaymentRefundPenaltyAndWalletDestination() {
        RefundTransaction refund = refund("25200.00", RefundStatus.SUCCEEDED, "WALLET");
        when(payments.findByUserIdAndPurpose(eq(PATIENT_ID), eq(PaymentPurpose.APPOINTMENT), any()))
                .thenReturn(new PageImpl<>(List.of(payment)));
        when(payments.countByUserIdAndPurpose(PATIENT_ID, PaymentPurpose.APPOINTMENT)).thenReturn(1L);
        when(refunds.findByPaymentUserIdOrderByCreatedAtDescIdDesc(eq(PATIENT_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(refund)));
        when(refunds.countByPaymentUserId(PATIENT_ID)).thenReturn(1L);

        var page = service.history(PATIENT_ID, PageRequest.of(0, 20));

        assertEquals(2, page.content().size());
        var refundEntry = page.content().getFirst();
        assertEquals("APPOINTMENT_REFUND", refundEntry.entryType());
        assertEquals(0, new BigDecimal("25200.00").compareTo(refundEntry.amount()));
        assertEquals(0, new BigDecimal("28000.00").compareTo(refundEntry.capturedAmount()));
        assertEquals("SUCCEEDED", refundEntry.status());
        assertEquals("WALLET", refundEntry.refundDestination());
        assertEquals(0, new BigDecimal("2800.00").compareTo(refundEntry.cancellationPenaltyAmount()));
        assertEquals(0, new BigDecimal("25000.00").compareTo(refundEntry.doctorAllocationAmount()));
        assertEquals(0, new BigDecimal("3000.00").compareTo(refundEntry.hamyarCommissionAmount()));
        assertNotNull(refundEntry.completedAt());

        var paymentEntry = page.content().get(1);
        assertEquals("APPOINTMENT_PAYMENT", paymentEntry.entryType());
        assertEquals(0, new BigDecimal("28000.00").compareTo(paymentEntry.amount()));
        assertEquals("APPROVED", paymentEntry.status());
        assertNull(paymentEntry.refundDestination());
    }

    @Test
    void pendingGatewayRefundIsNotReportedAsCompleted() {
        RefundTransaction refund = refund("25200.00", RefundStatus.PENDING, "SIMULATED");
        when(payments.findByUserIdAndPurpose(eq(PATIENT_ID), eq(PaymentPurpose.APPOINTMENT), any()))
                .thenReturn(new PageImpl<>(List.of(payment)));
        when(payments.countByUserIdAndPurpose(PATIENT_ID, PaymentPurpose.APPOINTMENT)).thenReturn(1L);
        when(refunds.findByPaymentUserIdOrderByCreatedAtDescIdDesc(eq(PATIENT_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(refund)));
        when(refunds.countByPaymentUserId(PATIENT_ID)).thenReturn(1L);

        var entry = service.history(PATIENT_ID, PageRequest.of(0, 20)).content().getFirst();

        assertEquals("PENDING", entry.status());
        assertFalse("SUCCEEDED".equals(entry.status()));
        assertNull(entry.completedAt());
        assertEquals("GATEWAY", entry.refundDestination());
        assertTrue(entry.statusMessage().contains("صف پردازش"));
    }

    @Test
    void failedGatewayRefundKeepsFailedStatusAndSafeRetryCode() {
        RefundTransaction refund = refund("25200.00", RefundStatus.FAILED, "SIMULATED");
        when(payments.findByUserIdAndPurpose(eq(PATIENT_ID), eq(PaymentPurpose.APPOINTMENT), any()))
                .thenReturn(new PageImpl<>(List.of(payment)));
        when(payments.countByUserIdAndPurpose(PATIENT_ID, PaymentPurpose.APPOINTMENT)).thenReturn(1L);
        when(refunds.findByPaymentUserIdOrderByCreatedAtDescIdDesc(eq(PATIENT_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(refund)));
        when(refunds.countByPaymentUserId(PATIENT_ID)).thenReturn(1L);

        var entry = service.history(PATIENT_ID, PageRequest.of(0, 20)).content().getFirst();

        assertEquals("FAILED", entry.status());
        assertEquals("REFUND_RETRY_PENDING", entry.publicFailureCode());
        assertNull(entry.completedAt());
        assertEquals("GATEWAY", entry.refundDestination());
    }

    @Test
    void fullRefundShowsZeroPenaltyAndFullGrossRefund() {
        RefundTransaction refund = refund("28000.00", RefundStatus.SUCCEEDED, "WALLET");
        when(payments.findByUserIdAndPurpose(eq(PATIENT_ID), eq(PaymentPurpose.APPOINTMENT), any()))
                .thenReturn(new PageImpl<>(List.of(payment)));
        when(payments.countByUserIdAndPurpose(PATIENT_ID, PaymentPurpose.APPOINTMENT)).thenReturn(1L);
        when(refunds.findByPaymentUserIdOrderByCreatedAtDescIdDesc(eq(PATIENT_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(refund)));
        when(refunds.countByPaymentUserId(PATIENT_ID)).thenReturn(1L);

        var entry = service.history(PATIENT_ID, PageRequest.of(0, 20)).content().getFirst();

        assertEquals(0, new BigDecimal("28000.00").compareTo(entry.amount()));
        assertEquals(0, new BigDecimal("2800.00").compareTo(entry.cancellationPenaltyAmount()));
        assertEquals("SUCCEEDED", entry.status());
    }

    @Test
    void repeatedReadsAreStableAndNeverWriteFinancialRecords() {
        stubEmptyRefunds(payment);
        when(refunds.findByPaymentUserIdOrderByCreatedAtDescIdDesc(eq(PATIENT_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(refunds.countByPaymentUserId(PATIENT_ID)).thenReturn(0L);

        var first = service.history(PATIENT_ID, PageRequest.of(0, 20));
        var second = service.history(PATIENT_ID, PageRequest.of(0, 20));

        assertEquals(1, first.content().size());
        assertEquals(first.content().get(0).id(), second.content().get(0).id());
        verify(payments, never()).save(any());
        verify(payments, never()).saveAndFlush(any());
        verify(refunds, never()).save(any());
        verify(refunds, never()).saveAndFlush(any());
    }

    @Test
    void legacyPaymentWithoutCommissionSnapshotStillAppearsUnchanged() {
        Payment legacy = new Payment(patient, new BigDecimal("400000.00"), "Legacy appointment",
                "MOCK");
        TestFixtures.setField(legacy, "id", PAYMENT_ID);
        TestFixtures.setField(legacy, "createdAt", NOW);
        stubEmptyRefunds(legacy);
        when(refunds.findByPaymentUserIdOrderByCreatedAtDescIdDesc(eq(PATIENT_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(refunds.countByPaymentUserId(PATIENT_ID)).thenReturn(0L);

        var entry = service.history(PATIENT_ID, PageRequest.of(0, 20)).content().getFirst();

        assertEquals("APPOINTMENT_PAYMENT", entry.entryType());
        assertEquals(0, new BigDecimal("400000.00").compareTo(entry.amount()));
        assertNull(entry.doctorAllocationAmount());
        assertNull(entry.hamyarCommissionAmount());
        assertEquals("PENDING", entry.status());
    }

    @Test
    void historyIsOwnedByTheAuthenticatedPatientOnly() {
        when(payments.findByUserIdAndPurpose(eq(999L), eq(PaymentPurpose.APPOINTMENT), any()))
                .thenReturn(new PageImpl<>(List.of()));
        when(payments.countByUserIdAndPurpose(999L, PaymentPurpose.APPOINTMENT)).thenReturn(0L);
        when(refunds.findByPaymentUserIdOrderByCreatedAtDescIdDesc(eq(999L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(refunds.countByPaymentUserId(999L)).thenReturn(0L);

        var page = service.history(999L, PageRequest.of(0, 20));

        assertEquals(0, page.content().size());
    }
}

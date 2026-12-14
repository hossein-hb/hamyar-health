package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.payment.service.RefundQueryService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class RefundQueryServiceTest {

    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final RefundTransactionRepository refunds = mock(RefundTransactionRepository.class);
    private final RefundQueryService service = new RefundQueryService(payments, refunds);

    @Test
    void patientCannotDiscoverAnotherPatientsPaymentThroughRefundHistory() {
        when(payments.findByIdAndUserId(44L, 7L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.forPayment(44L, 7L,
                RoleName.PATIENT, PageRequest.of(0, 20)));
        verify(refunds, never()).findByPaymentIdAndPaymentUserIdOrderByCreatedAtDesc(44L, 7L,
                PageRequest.of(0, 20));
    }

    @Test
    void doctorCannotReadPatientRefundHistory() {
        assertThrows(ForbiddenOperationException.class, () -> service.forPayment(44L, 8L,
                RoleName.DOCTOR, PageRequest.of(0, 20)));
        verify(payments, never()).existsById(44L);
    }

    @Test
    void exhaustedRefundIsReportedAsTerminalNotAutomaticallyRetrying() {
        Payment payment = mock(Payment.class);
        RefundTransaction refund = mock(RefundTransaction.class);
        when(payments.existsById(44L)).thenReturn(true);
        when(refunds.findByPaymentIdOrderByCreatedAtDesc(org.mockito.ArgumentMatchers.eq(44L), any()))
                .thenReturn(new PageImpl<>(List.of(refund)));
        when(refund.getId()).thenReturn(101L);
        when(refund.getPayment()).thenReturn(payment);
        when(payment.getId()).thenReturn(44L);
        when(refund.getAmount()).thenReturn(new BigDecimal("12.50"));
        when(refund.getCurrency()).thenReturn("IRT");
        when(refund.getStatus()).thenReturn(RefundStatus.EXHAUSTED);
        when(refund.getExecutionMode()).thenReturn("SIMULATED");
        when(refund.getCreatedAt()).thenReturn(Instant.parse("2026-12-12T10:00:00Z"));
        when(refund.getUpdatedAt()).thenReturn(Instant.parse("2026-12-12T10:01:00Z"));

        var response = service.forPayment(44L, 99L, RoleName.ADMIN, PageRequest.of(0, 20));

        assertEquals("REFUND_RETRY_EXHAUSTED", response.content().getFirst().publicFailureCode());
        assertTrue(response.content().getFirst().statusMessage().contains("پایان یافته"));
        assertFalse(response.content().getFirst().statusMessage().contains("برنامه‌ریزی شده"));
    }

    @Test
    void patientStatusMappingDistinguishesPendingProcessingRetryableAndExhausted() {
        var pending = patientResponseFor(RefundStatus.PENDING);
        var processing = patientResponseFor(RefundStatus.PROCESSING);
        var failed = patientResponseFor(RefundStatus.FAILED);
        var exhausted = patientResponseFor(RefundStatus.EXHAUSTED);

        assertEquals(RefundStatus.PENDING, pending.status());
        assertEquals("بازپرداخت در صف پردازش قرار دارد.", pending.statusMessage());
        assertEquals(RefundStatus.PROCESSING, processing.status());
        assertEquals("بازپرداخت در حال پردازش است.", processing.statusMessage());
        assertFalse(pending.statusMessage().equals(processing.statusMessage()));
        assertEquals("REFUND_RETRY_PENDING", failed.publicFailureCode());
        assertTrue(failed.statusMessage().contains("برای تلاش مجدد برنامه‌ریزی شده است"));
        assertEquals("REFUND_RETRY_EXHAUSTED", exhausted.publicFailureCode());
        assertTrue(exhausted.statusMessage().contains("پایان یافته"));
        assertFalse(exhausted.statusMessage().contains("برنامه‌ریزی شده"));
    }

    @Test
    void refundResponseOmitsProviderReferenceAndRawFailureDetails() {
        Payment payment = mock(Payment.class);
        RefundTransaction refund = mock(RefundTransaction.class);
        when(payments.existsById(44L)).thenReturn(true);
        when(refunds.findByPaymentIdOrderByCreatedAtDesc(org.mockito.ArgumentMatchers.eq(44L), any()))
                .thenReturn(new PageImpl<>(List.of(refund)));
        when(refund.getId()).thenReturn(101L);
        when(refund.getPayment()).thenReturn(payment);
        when(payment.getId()).thenReturn(44L);
        when(refund.getAmount()).thenReturn(new BigDecimal("12.50"));
        when(refund.getCurrency()).thenReturn("IRT");
        when(refund.getStatus()).thenReturn(RefundStatus.FAILED);
        when(refund.getCreatedAt()).thenReturn(Instant.parse("2026-12-12T10:00:00Z"));
        when(refund.getUpdatedAt()).thenReturn(Instant.parse("2026-12-12T10:01:00Z"));
        when(refund.getCompletedAt()).thenReturn(null);
        when(refund.getGatewayReference()).thenReturn("private-provider-ref");
        when(refund.getFailureMessage()).thenReturn("provider exception with sensitive details");

        var response = service.forPayment(44L, 99L, RoleName.ADMIN, PageRequest.of(0, 20));

        assertEquals(1, response.content().size());
        assertEquals("REFUND_RETRY_PENDING", response.content().getFirst().publicFailureCode());
        assertFalse(List.of(response.content().getFirst().getClass().getRecordComponents()).stream()
                .anyMatch(component -> component.getName().toLowerCase().contains("gateway")
                        || component.getName().toLowerCase().contains("failuremessage")));
    }

    private static ir.ArkByte.hamyar.payment.api.dto.PatientRefundResponse patientResponseFor(
            RefundStatus status) {
        PaymentRepository paymentRepository = mock(PaymentRepository.class);
        RefundTransactionRepository refundRepository = mock(RefundTransactionRepository.class);
        Payment payment = mock(Payment.class);
        RefundTransaction refund = mock(RefundTransaction.class);
        when(paymentRepository.findByIdAndUserId(44L, 7L)).thenReturn(Optional.of(payment));
        when(refundRepository.findByPaymentIdAndPaymentUserIdOrderByCreatedAtDesc(eq(44L), eq(7L), any()))
                .thenReturn(new PageImpl<>(List.of(refund)));
        when(refund.getId()).thenReturn(101L);
        when(refund.getPayment()).thenReturn(payment);
        when(payment.getId()).thenReturn(44L);
        when(refund.getAmount()).thenReturn(new BigDecimal("12.50"));
        when(refund.getCurrency()).thenReturn("IRT");
        when(refund.getStatus()).thenReturn(status);
        when(refund.getCreatedAt()).thenReturn(Instant.parse("2026-12-12T10:00:00Z"));
        when(refund.getUpdatedAt()).thenReturn(Instant.parse("2026-12-12T10:01:00Z"));

        return new RefundQueryService(paymentRepository, refundRepository)
                .forPayment(44L, 7L, RoleName.PATIENT, PageRequest.of(0, 20))
                .content().getFirst();
    }
}

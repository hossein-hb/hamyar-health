package ir.ArkByte.hamyar.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import ir.ArkByte.hamyar.payment.domain.AppointmentCancellation;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.RefundRequest;
import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.gateway.RefundResult;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundRequestRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialLedgerService;
import ir.ArkByte.hamyar.payment.service.RefundCompletionService;
import ir.ArkByte.hamyar.payment.service.RefundRequestStateService;
import org.junit.jupiter.api.Test;

class RefundCompletionServiceTest {

    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final RefundTransactionRepository refunds = mock(RefundTransactionRepository.class);
    private final CancellationFinancialLedgerService ledgers = mock(CancellationFinancialLedgerService.class);
    private final RefundRequestRepository requests = mock(RefundRequestRepository.class);
    private final RefundRequestStateService states = mock(RefundRequestStateService.class);
    private final RefundCompletionService service = new RefundCompletionService(payments, refunds, ledgers,
            requests, states);
    private static final UUID CLAIM_TOKEN = UUID.fromString("b62ac73b-1242-481a-9f18-dc83729589fd");

    @Test
    void unconfirmedOrNonSimulatedResultsFailClosedWithoutPostingLedgerReversals() {
        var context = processingRefund();

        service.complete(30L, CLAIM_TOKEN,
                new RefundResult(true, "REAL-REFERENCE", null, "Not a Mock confirmation", false),
                Instant.parse("2026-12-11T12:00:00Z"));

        verify(context.refund()).markFailed(eq("REFUND_NOT_CONFIRMED"), anyString(), any(Instant.class));
        verify(context.payment(), never()).completeRefund(any(BigDecimal.class));
        verify(payments, never()).save(context.payment());
        verify(ledgers, never()).finalizeRefund(any(), any(), eq(30L));
    }

    @Test
    void blankSimulatedReferenceIsNotAcceptedAsRefundConfirmation() {
        var context = processingRefund();

        service.complete(30L, CLAIM_TOKEN,
                new RefundResult(true, "  ", null, "Malformed confirmation", true),
                Instant.parse("2026-12-11T12:00:00Z"));

        verify(context.refund()).markFailed(eq("REFUND_NOT_CONFIRMED"), anyString(), any(Instant.class));
        verify(context.payment(), never()).completeRefund(any(BigDecimal.class));
        verify(ledgers, never()).finalizeRefund(any(), any(), eq(30L));
    }

    @Test
    void reclaimedRefundCannotBeFinalizedByStaleWorkerToken() {
        var context = processingRefund();

        service.complete(30L, UUID.fromString("9ab9ebde-5725-4eb6-93fd-65d12f32d23d"),
                new RefundResult(true, "STALE", null, "Stale result", true),
                Instant.parse("2026-12-11T12:00:00Z"));

        verify(context.payment(), never()).completeRefund(any(BigDecimal.class));
        verify(refunds, never()).save(context.refund());
        verify(payments, never()).save(context.payment());
        verify(ledgers, never()).finalizeRefund(any(), any(), eq(30L));
    }

    @Test
    void walletRefundCannotUseGatewayCompletion() {
        var context = processingRefund();
        when(context.refund().getExecutionMode()).thenReturn("WALLET");

        assertThrows(IllegalStateException.class, () -> service.complete(30L, CLAIM_TOKEN,
                new RefundResult(true, "should-not-be-used", null, "confirmed", true),
                Instant.parse("2026-12-11T12:00:00Z")));

        verify(context.payment(), never()).completeRefund(any(BigDecimal.class));
        verify(refunds, never()).save(context.refund());
        verify(payments, never()).save(context.payment());
        verify(ledgers, never()).finalizeRefund(any(), any(), eq(30L));
    }

    @Test
    void fifthFailedAttemptIsMarkedTerminalWithFailureDetails() {
        var context = processingRefund();
        when(context.refund().getAttemptCount()).thenReturn(5);
        var now = Instant.parse("2026-12-11T12:00:00Z");

        service.complete(30L, CLAIM_TOKEN,
                new RefundResult(false, null, "TEMPORARY_FAILURE", "Still not confirmed", true), now);

        verify(context.refund()).markExhausted("TEMPORARY_FAILURE", "Still not confirmed", now);
        verify(context.refund(), never()).markFailed(anyString(), anyString(), any(Instant.class));
        verify(refunds).save(context.refund());
    }

    @Test
    void firstFailedAttemptUsesTheConfiguredThirtySecondBackoff() {
        var context = processingRefund();
        var now = Instant.parse("2026-12-11T12:00:00Z");

        service.complete(30L, CLAIM_TOKEN,
                new RefundResult(false, null, "TEMPORARY_FAILURE", "Try again", true), now);

        verify(context.refund()).markFailed("TEMPORARY_FAILURE", "Try again", now.plusSeconds(30));
    }

    @Test
    void validSimulatedConfirmationCompletesRefundAndPostsCompensatingEntries() {
        var context = processingRefund();
        var now = Instant.parse("2026-12-11T12:00:00Z");

        service.complete(30L, CLAIM_TOKEN,
                new RefundResult(true, "MOCK-REFUND-30", null,
                        "Simulated refund confirmed; no money was transferred.", true), now);

        verify(context.payment()).completeRefund(new BigDecimal("25.00"));
        verify(context.refund()).markSucceeded("MOCK-REFUND-30", now);
        verify(payments).save(context.payment());
        verify(refunds).save(context.refund());
        verify(ledgers).finalizeRefund(context.payment(), context.refund().getCancellation(), 30L);
    }

    @Test
    void confirmedRequestRefundTransitionsRequestAndPostsRequestLedger() {
        var context = processingRequestRefund();
        var now = Instant.parse("2026-12-11T12:00:00Z");

        service.complete(30L, CLAIM_TOKEN,
                new RefundResult(true, "MOCK-REFUND-30", null, "confirmed", true), now);

        verify(context.payment()).completeRefund(new BigDecimal("25.00"));
        verify(context.refund()).markSucceeded("MOCK-REFUND-30", now);
        verify(requests).save(context.request());
        verify(ledgers).finalizeRefundRequest(context.payment(), context.request());
        verify(ledgers, never()).finalizeRefund(any(), any(), any());
        verify(states).recordEvent(eq(context.request()), eq(RefundRequestStatus.PROCESSING),
                eq(RefundRequestStatus.SUCCEEDED), any(), eq("SYSTEM"), anyString(),
                anyString(), eq(now));
    }

    @Test
    void providerFailureMarksRequestFailedWithoutCompletingPaymentOrLedger() {
        var context = processingRequestRefund();
        var now = Instant.parse("2026-12-11T12:00:00Z");

        service.complete(30L, CLAIM_TOKEN,
                new RefundResult(false, null, "TEMPORARY_FAILURE", "Try again", true), now);

        verify(context.payment(), never()).completeRefund(any(BigDecimal.class));
        verify(ledgers, never()).finalizeRefundRequest(any(), any());
        verify(states).recordEvent(eq(context.request()), eq(RefundRequestStatus.PROCESSING),
                eq(RefundRequestStatus.FAILED), any(), eq("SYSTEM"), anyString(), anyString(),
                eq(now));
    }

    @Test
    void exhaustedRequestRefundMarksRequestExhausted() {
        var context = processingRequestRefund();
        var now = Instant.parse("2026-12-11T12:00:00Z");
        when(context.refund().getAttemptCount()).thenReturn(5);

        service.complete(30L, CLAIM_TOKEN,
                new RefundResult(false, null, "FAILED", "Still not confirmed", true), now);

        verify(context.refund()).markExhausted("FAILED", "Still not confirmed", now);
        verify(states).recordEvent(eq(context.request()), eq(RefundRequestStatus.PROCESSING),
                eq(RefundRequestStatus.EXHAUSTED), any(), eq("SYSTEM"), anyString(), anyString(),
                eq(now));
    }

    private RefundContext processingRequestRefund() {
        RefundContext context = processingRefund();
        RefundRequest request = mock(RefundRequest.class);
        when(request.getId()).thenReturn(80L);
        when(request.getStatus()).thenReturn(RefundRequestStatus.PROCESSING);
        when(context.refund().getRefundRequest()).thenReturn(request);
        when(requests.findByIdForUpdate(80L)).thenReturn(Optional.of(request));
        return new RefundContext(context.payment(), context.refund(), request);
    }

    private RefundContext processingRefund() {
        Payment payment = mock(Payment.class);
        RefundTransaction refund = mock(RefundTransaction.class);
        AppointmentCancellation cancellation = mock(AppointmentCancellation.class);
        when(refunds.findById(30L)).thenReturn(Optional.of(refund));
        when(refund.getPayment()).thenReturn(payment);
        when(payment.getId()).thenReturn(40L);
        when(payments.findByIdForUpdate(40L)).thenReturn(Optional.of(payment));
        when(refunds.findByIdForUpdate(30L)).thenReturn(Optional.of(refund));
        when(refund.getStatus()).thenReturn(RefundStatus.PROCESSING);
        when(refund.getExecutionMode()).thenReturn("SIMULATED");
        when(refund.getId()).thenReturn(30L);
        when(refund.getAttemptCount()).thenReturn(1);
        when(refund.getClaimToken()).thenReturn(CLAIM_TOKEN);
        when(refund.getAmount()).thenReturn(new BigDecimal("25.00"));
        when(refund.getCancellation()).thenReturn(cancellation);
        return new RefundContext(payment, refund, null);
    }

    private record RefundContext(Payment payment, RefundTransaction refund, RefundRequest request) { }
}

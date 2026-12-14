package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.gateway.MockPaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.RefundResult;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.payment.service.RefundClaimService;
import ir.ArkByte.hamyar.payment.service.RefundCompletionService;
import ir.ArkByte.hamyar.payment.service.RefundOutboxWorker;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import org.junit.jupiter.api.Test;

class RefundOutboxWorkerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");
    private static final UUID CLAIM_TOKEN = UUID.fromString("b62ac73b-1242-481a-9f18-dc83729589fd");
    private final RefundTransactionRepository refunds = mock(RefundTransactionRepository.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final RefundClaimService claims = mock(RefundClaimService.class);
    private final RefundCompletionService completions = mock(RefundCompletionService.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void workerPassesValidMockConfirmationToCompletion() {
        Payment payment = payment();
        RefundClaimService.ClaimedRefund claim = claim();
        when(refunds.findDueIds(NOW, NOW.minusSeconds(300), 25)).thenReturn(List.of(10L));
        when(claims.claim(10L, NOW)).thenReturn(claim);
        when(payments.findById(40L)).thenReturn(Optional.of(payment));
        PaymentGateway gateway = new MockPaymentGateway("http://localhost:8080");

        int attempted = worker(gateway).processDueRefunds();

        assertEquals(1, attempted);
        verify(completions).complete(eq(10L), eq(CLAIM_TOKEN), argThat(result -> result != null
                && result.confirmed() && result.simulated()
                && result.reference().startsWith("MOCK-REFUND-40-")), eq(NOW));
    }

    @Test
    void walletModeClaimIsNeverSentToTheGateway() {
        var walletClaim = new RefundClaimService.ClaimedRefund(10L, 40L, new BigDecimal("25.00"),
                "refund-key-10", 1, CLAIM_TOKEN, "WALLET");
        when(refunds.findDueIds(NOW, NOW.minusSeconds(300), 25)).thenReturn(List.of(10L));
        when(claims.claim(10L, NOW)).thenReturn(walletClaim);
        PaymentGateway gateway = mock(PaymentGateway.class);

        int attempted = worker(gateway).processDueRefunds();

        assertEquals(0, attempted);
        verify(payments, never()).findById(any());
        verify(gateway, never()).refund(any(), any(), anyString());
        verify(completions, never()).complete(any(), any(), any(), any());
    }

    @Test
    void unsupportedGatewayFailureIsSentToCompletionAsUnconfirmed() {
        Payment payment = payment();
        when(refunds.findDueIds(NOW, NOW.minusSeconds(300), 25)).thenReturn(List.of(10L));
        when(claims.claim(10L, NOW)).thenReturn(claim());
        when(payments.findById(40L)).thenReturn(Optional.of(payment));
        PaymentGateway gateway = mock(PaymentGateway.class);
        when(gateway.refund(payment, new BigDecimal("25.00"), "refund-key-10"))
                .thenThrow(new UnsupportedOperationException("Refunds unsupported"));

        int attempted = worker(gateway).processDueRefunds();

        assertEquals(1, attempted);
        verify(completions).complete(eq(10L), eq(CLAIM_TOKEN), argThat(result -> result != null
                && !result.confirmed() && !result.simulated()
                && "UnsupportedOperationException".equals(result.failureCode())), eq(NOW));
    }

    private RefundOutboxWorker worker(PaymentGateway gateway) {
        return new RefundOutboxWorker(refunds, payments, gateway, claims, completions, clock);
    }

    private static Payment payment() {
        Payment payment = new Payment(TestFixtures.user(1L, RoleName.PATIENT),
                new BigDecimal("100.00"), "Appointment refund", "MOCK");
        TestFixtures.setField(payment, "id", 40L);
        return payment;
    }

    private static RefundClaimService.ClaimedRefund claim() {
        return new RefundClaimService.ClaimedRefund(10L, 40L, new BigDecimal("25.00"),
                "refund-key-10", 1, CLAIM_TOKEN, "SIMULATED");
    }
}

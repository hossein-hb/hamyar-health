package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import ir.ArkByte.hamyar.payment.domain.AppointmentCancellation;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.repository.RefundRequestRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.payment.service.RefundClaimService;
import ir.ArkByte.hamyar.payment.service.RefundRequestStateService;
import ir.ArkByte.hamyar.payment.service.RefundRetryPolicy;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import org.junit.jupiter.api.Test;

class RefundClaimServiceTest {

    @Test
    void eachLeaseGetsFreshClaimTokenWhileRefundIdempotencyKeyStaysStable() {
        Instant now = Instant.parse("2026-12-12T12:00:00Z");
        Payment payment = new Payment(TestFixtures.user(1L, RoleName.PATIENT),
                new BigDecimal("100.00"), "Refund", "MOCK");
        TestFixtures.setField(payment, "id", 2L);
        RefundTransaction refund = new RefundTransaction(payment, mock(AppointmentCancellation.class),
                new BigDecimal("40.00"), "stable-refund-key", now);
        TestFixtures.setField(refund, "id", 3L);
        RefundTransactionRepository repository = mock(RefundTransactionRepository.class);
        when(repository.claim(eq(3L), eq(now), eq(now.minusSeconds(300)), any(),
                eq(RefundRetryPolicy.MAX_ATTEMPTS)))
                .thenAnswer(invocation -> {
                    TestFixtures.setField(refund, "claimToken", invocation.getArgument(3));
                    return 1;
                });
        when(repository.findByIdForUpdate(3L)).thenReturn(Optional.of(refund));

        RefundClaimService service = new RefundClaimService(repository,
                mock(RefundRequestRepository.class), mock(RefundRequestStateService.class));
        var first = service.claim(3L, now);
        var second = service.claim(3L, now);

        assertNotNull(first);
        assertNotNull(second);
        assertNotEquals(first.claimToken(), second.claimToken());
        assertEquals("stable-refund-key", first.idempotencyKey());
        assertEquals(first.idempotencyKey(), second.idempotencyKey());
    }
}

package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Atomically claims durable refund outbox rows before any provider call is made. */
@Service
public class RefundClaimService {

    private static final long CLAIM_TIMEOUT_SECONDS = 300;
    private final RefundTransactionRepository refunds;

    public RefundClaimService(RefundTransactionRepository refunds) {
        this.refunds = refunds;
    }

    @Transactional
    public ClaimedRefund claim(Long refundId, Instant now) {
        UUID claimToken = UUID.randomUUID();
        if (refunds.claim(refundId, now, now.minusSeconds(CLAIM_TIMEOUT_SECONDS), claimToken,
                RefundRetryPolicy.MAX_ATTEMPTS) == 0) {
            return null;
        }
        var refund = refunds.findByIdForUpdate(refundId).orElse(null);
        if (refund == null || !claimToken.equals(refund.getClaimToken())
                || !"SIMULATED".equals(refund.getExecutionMode())) {
            return null;
        }
        return new ClaimedRefund(refund.getId(), refund.getPayment().getId(), refund.getAmount(),
                refund.getIdempotencyKey(), refund.getAttemptCount(), refund.getClaimToken(),
                refund.getExecutionMode());
    }

    public record ClaimedRefund(Long refundId, Long paymentId, BigDecimal amount,
                                String idempotencyKey, int attemptCount, UUID claimToken,
                                String executionMode) { }
}

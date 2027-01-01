package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;
import ir.ArkByte.hamyar.payment.repository.RefundRequestRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Atomically claims durable refund outbox rows before any provider call is made. */
@Service
public class RefundClaimService {

    private static final long CLAIM_TIMEOUT_SECONDS = 300;
    private final RefundTransactionRepository refunds;
    private final RefundRequestRepository requests;
    private final RefundRequestStateService states;

    public RefundClaimService(RefundTransactionRepository refunds,
                              RefundRequestRepository requests,
                              RefundRequestStateService states) {
        this.refunds = refunds;
        this.requests = requests;
        this.states = states;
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
        if (refund.getRefundRequest() != null) {
            var request = requests.findByIdForUpdate(refund.getRefundRequest().getId()).orElse(null);
            if (request == null) {
                return null;
            }
            if (request.getStatus() != RefundRequestStatus.PROCESSING) {
                RefundRequestStatus previous = request.getStatus();
                request.transitionTo(RefundRequestStatus.PROCESSING, now);
                requests.save(request);
                states.recordEvent(request, previous, RefundRequestStatus.PROCESSING, null,
                        "SYSTEM", "پردازش بازپرداخت توسط درگاه آغاز شد",
                        "{\"refundId\":" + refund.getId() + ",\"attempt\":"
                                + refund.getAttemptCount() + "}", now);
            }
        }
        return new ClaimedRefund(refund.getId(), refund.getPayment().getId(), refund.getAmount(),
                refund.getIdempotencyKey(), refund.getAttemptCount(), refund.getClaimToken(),
                refund.getExecutionMode());
    }

    public record ClaimedRefund(Long refundId, Long paymentId, BigDecimal amount,
                                String idempotencyKey, int attemptCount, UUID claimToken,
                                String executionMode) { }
}

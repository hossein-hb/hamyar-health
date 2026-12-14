package ir.ArkByte.hamyar.payment.service;

import java.time.Clock;

import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.RefundResult;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Dispatches claimed refunds outside database transactions and persists results afterwards. */
@Service
public class RefundOutboxWorker {

    private static final int BATCH_SIZE = 25;
    private final RefundTransactionRepository refunds;
    private final PaymentRepository payments;
    private final PaymentGateway gateway;
    private final RefundClaimService claims;
    private final RefundCompletionService completions;
    private final Clock clock;

    public RefundOutboxWorker(RefundTransactionRepository refunds, PaymentRepository payments,
                              PaymentGateway gateway, RefundClaimService claims,
                              RefundCompletionService completions, Clock clock) {
        this.refunds = refunds;
        this.payments = payments;
        this.gateway = gateway;
        this.claims = claims;
        this.completions = completions;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${hamyar.payment.refund.poll-interval-ms:5000}")
    public int processDueRefunds() {
        var now = clock.instant();
        var ids = refunds.findDueIds(now, now.minusSeconds(300), BATCH_SIZE);
        int attempted = 0;
        for (Long id : ids) {
            var claim = claims.claim(id, clock.instant());
            if (claim == null || !"SIMULATED".equals(claim.executionMode())) {
                continue;
            }
            attempted++;
            RefundResult result;
            try {
                var payment = payments.findById(claim.paymentId()).orElse(null);
                result = payment == null
                        ? new RefundResult(false, null, "PAYMENT_NOT_FOUND",
                                "Refund payment record was not found.", false)
                        : gateway.refund(payment, claim.amount(), claim.idempotencyKey());
            } catch (RuntimeException exception) {
                result = new RefundResult(false, null, exception.getClass().getSimpleName(),
                        "Refund provider call failed; retry scheduled.", false);
            }
            completions.complete(claim.refundId(), claim.claimToken(), result, clock.instant());
        }
        return attempted;
    }
}

package ir.ArkByte.hamyar.payment.service;

import java.time.Instant;
import java.util.UUID;

import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import ir.ArkByte.hamyar.payment.gateway.RefundResult;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persists provider outcomes after the external call has completed, using payment then refund locks. */
@Service
public class RefundCompletionService {

    private final PaymentRepository payments;
    private final RefundTransactionRepository refunds;
    private final CancellationFinancialLedgerService financialLedgers;

    public RefundCompletionService(PaymentRepository payments, RefundTransactionRepository refunds,
                                   CancellationFinancialLedgerService financialLedgers) {
        this.payments = payments;
        this.refunds = refunds;
        this.financialLedgers = financialLedgers;
    }

    @Transactional
    public void complete(Long refundId, UUID claimToken, RefundResult result, Instant now) {
        var snapshot = refunds.findById(refundId)
                .orElseThrow(() -> new ResourceNotFoundException("بازپرداخت یافت نشد"));
        Payment payment = payments.findByIdForUpdate(snapshot.getPayment().getId())
                .orElseThrow(() -> new ResourceNotFoundException("پرداخت یافت نشد"));
        var refund = refunds.findByIdForUpdate(refundId)
                .orElseThrow(() -> new ResourceNotFoundException("بازپرداخت یافت نشد"));
        if (!"SIMULATED".equals(refund.getExecutionMode())) {
            throw new IllegalStateException("Only simulated gateway refunds can use gateway completion");
        }
        if (refund.getStatus() != RefundStatus.PROCESSING || claimToken == null
                || !claimToken.equals(refund.getClaimToken())) {
            return;
        }

        if (result != null && result.confirmed() && result.simulated()
                && result.reference() != null && !result.reference().isBlank()
                && result.reference().length() <= 120) {
            payment.completeRefund(refund.getAmount());
            refund.markSucceeded(result.reference(), now);
            payments.save(payment);
            refunds.save(refund);
            financialLedgers.finalizeRefund(payment, refund.getCancellation(), refund.getId());
            return;
        }

        String code = result == null || result.failureCode() == null
                ? "REFUND_NOT_CONFIRMED" : truncate(result.failureCode(), 80);
        String message = result == null || result.message() == null
                ? "Gateway did not confirm the refund." : truncate(result.message(), 500);
        if (RefundRetryPolicy.exhausted(refund.getAttemptCount())) {
            refund.markExhausted(code, message, now);
        } else {
            var retryAt = now.plus(RefundRetryPolicy.delayAfterFailedAttempt(refund.getAttemptCount()));
            refund.markFailed(code, message, retryAt);
        }
        refunds.save(refund);
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}

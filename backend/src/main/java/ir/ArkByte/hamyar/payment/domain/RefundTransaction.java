package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Durable refund decision; gateway refunds are simulated and wallet refunds are internal credits. */
@Entity
@Table(name = "refund_transactions")
public class RefundTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private Payment payment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancellation_id", updatable = false)
    private AppointmentCancellation cancellation;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refund_request_id", unique = true, updatable = false)
    private RefundRequest refundRequest;

    @NotNull
    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @NotNull
    @Column(nullable = false, length = 3, updatable = false)
    private String currency = "IRT";

    @NotNull @Size(max = 80)
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 80, updatable = false)
    private String idempotencyKey;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private RefundStatus status = RefundStatus.PENDING;

    @NotNull
    @Column(name = "execution_mode", nullable = false, length = 12, updatable = false)
    private String executionMode = "SIMULATED";

    @NotNull
    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @NotNull
    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    @Column(name = "claim_token")
    private UUID claimToken;

    @Size(max = 120)
    @Column(name = "gateway_reference", length = 120)
    private String gatewayReference;

    @Size(max = 80)
    @Column(name = "failure_code", length = 80)
    private String failureCode;

    @Size(max = 500)
    @Column(name = "failure_message", length = 500)
    private String failureMessage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected RefundTransaction() { }

    public RefundTransaction(Payment payment, AppointmentCancellation cancellation, BigDecimal amount,
                             String idempotencyKey, Instant nextAttemptAt) {
        this(payment, cancellation, amount, idempotencyKey, nextAttemptAt, "SIMULATED");
    }

    public RefundTransaction(Payment payment, AppointmentCancellation cancellation, BigDecimal amount,
                             String idempotencyKey, Instant nextAttemptAt, String executionMode) {
        this.payment = payment;
        this.cancellation = cancellation;
        this.amount = amount;
        this.idempotencyKey = idempotencyKey;
        this.nextAttemptAt = nextAttemptAt;
        this.executionMode = executionMode;
    }

    public RefundTransaction(Payment payment, RefundRequest refundRequest, BigDecimal amount,
                             String idempotencyKey, Instant nextAttemptAt, String executionMode) {
        this.payment = payment;
        this.refundRequest = refundRequest;
        this.amount = amount;
        this.idempotencyKey = idempotencyKey;
        this.nextAttemptAt = nextAttemptAt;
        this.executionMode = executionMode;
    }

    public void markProcessing(Instant now, UUID token) {
        status = RefundStatus.PROCESSING;
        attemptCount++;
        claimedAt = now;
        claimToken = token;
        failureCode = null;
        failureMessage = null;
    }

    public void markSucceeded(String reference, Instant now) {
        status = RefundStatus.SUCCEEDED;
        gatewayReference = reference;
        completedAt = now;
        claimedAt = null;
        claimToken = null;
        failureCode = null;
        failureMessage = null;
    }

    public void markWalletSucceeded(Instant now) {
        if (!"WALLET".equals(executionMode)) {
            throw new IllegalStateException("Only wallet refunds can complete without a provider reference");
        }
        status = RefundStatus.SUCCEEDED;
        gatewayReference = null;
        completedAt = now;
        claimedAt = null;
        claimToken = null;
        failureCode = null;
        failureMessage = null;
    }

    public void markFailed(String code, String message, Instant retryAt) {
        status = RefundStatus.FAILED;
        failureCode = code;
        failureMessage = message;
        nextAttemptAt = retryAt;
        claimedAt = null;
        claimToken = null;
    }

    public void markExhausted(String code, String message, Instant now) {
        status = RefundStatus.EXHAUSTED;
        failureCode = code;
        failureMessage = message;
        completedAt = now;
        claimedAt = null;
        claimToken = null;
    }

    public Long getId() { return id; }
    public Payment getPayment() { return payment; }
    public AppointmentCancellation getCancellation() { return cancellation; }
    public RefundRequest getRefundRequest() { return refundRequest; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public RefundStatus getStatus() { return status; }
    public String getExecutionMode() { return executionMode; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Instant getClaimedAt() { return claimedAt; }
    public UUID getClaimToken() { return claimToken; }
    public String getGatewayReference() { return gatewayReference; }
    public String getFailureCode() { return failureCode; }
    public String getFailureMessage() { return failureMessage; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
}

package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.user.domain.User;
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
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** A patient's request for a refund of an existing successful appointment payment. */
@Entity
@Table(name = "refund_requests")
public class RefundRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private Payment payment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id", updatable = false)
    private Appointment appointment;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_user_id", nullable = false, updatable = false)
    private User requester;

    @NotNull
    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @NotNull
    @Column(nullable = false, length = 3, updatable = false)
    private String currency = "IRT";

    @NotNull
    @Size(max = 500)
    @Column(nullable = false, length = 500, updatable = false)
    private String reason;

    @NotNull
    @Size(max = 80)
    @Column(name = "idempotency_key", nullable = false, length = 80, updatable = false)
    private String idempotencyKey;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private RefundRequestStatus status = RefundRequestStatus.PENDING_REVIEW;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_user_id")
    private User reviewer;

    @Size(max = 500)
    @Column(name = "decision_reason", length = 500)
    private String decisionReason;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Size(max = 12)
    @Column(name = "execution_mode", length = 12)
    private String executionMode;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected RefundRequest() { }

    public RefundRequest(Payment payment, User requester, BigDecimal amount, String reason,
                         String idempotencyKey) {
        this.payment = payment;
        this.appointment = payment.getAppointment();
        this.requester = requester;
        this.amount = amount;
        this.reason = reason;
        this.idempotencyKey = idempotencyKey;
    }

    public void approve(User reviewer, String reason, String executionMode, Instant now) {
        if (status != RefundRequestStatus.PENDING_REVIEW) {
            throw new IllegalStateException("Only a pending refund request can be approved");
        }
        this.reviewer = reviewer;
        this.decisionReason = reason;
        this.decidedAt = now;
        this.executionMode = executionMode;
        this.status = RefundRequestStatus.APPROVED;
    }

    public void reject(User reviewer, String reason, Instant now) {
        if (status != RefundRequestStatus.PENDING_REVIEW) {
            throw new IllegalStateException("Only a pending refund request can be rejected");
        }
        this.reviewer = reviewer;
        this.decisionReason = reason;
        this.decidedAt = now;
        this.status = RefundRequestStatus.REJECTED;
    }

    public void transitionTo(RefundRequestStatus next, Instant now) {
        if (next == null) {
            throw new IllegalArgumentException("Refund request status is required");
        }
        if (status == next) {
            return;
        }
        boolean allowed = switch (status) {
            case APPROVED -> next == RefundRequestStatus.PROCESSING
                    || next == RefundRequestStatus.SUCCEEDED
                    || next == RefundRequestStatus.MANUAL_PROCESSING;
            case PROCESSING -> next == RefundRequestStatus.SUCCEEDED
                    || next == RefundRequestStatus.FAILED
                    || next == RefundRequestStatus.EXHAUSTED;
            case FAILED -> next == RefundRequestStatus.PROCESSING
                    || next == RefundRequestStatus.EXHAUSTED;
            case MANUAL_PROCESSING -> next == RefundRequestStatus.SUCCEEDED;
            default -> false;
        };
        if (!allowed) {
            throw new IllegalStateException("Invalid refund request transition: " + status + " -> " + next);
        }
        this.status = next;
        if (next == RefundRequestStatus.SUCCEEDED || next == RefundRequestStatus.EXHAUSTED) {
            this.completedAt = now;
        }
    }

    public Long getId() { return id; }
    public Payment getPayment() { return payment; }
    public Appointment getAppointment() { return appointment; }
    public User getRequester() { return requester; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getReason() { return reason; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public RefundRequestStatus getStatus() { return status; }
    public User getReviewer() { return reviewer; }
    public String getDecisionReason() { return decisionReason; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getExecutionMode() { return executionMode; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
}

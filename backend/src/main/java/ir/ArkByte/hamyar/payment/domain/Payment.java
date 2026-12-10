package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;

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

/** A user's payment request, persisted independently from a particular gateway implementation. */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @NotNull
    @Column(name = "amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @NotNull
    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency = "IRT";

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private PaymentStatus status = PaymentStatus.PENDING;

    @NotNull
    @Size(max = 40)
    @Column(name = "gateway", nullable = false, length = 40, updatable = false)
    private String gateway;

    @Size(max = 120)
    @Column(name = "gateway_reference", length = 120)
    private String gatewayReference;

    @Size(max = 120)
    @Column(name = "authority", length = 120, unique = true)
    private String authority;

    @Size(max = 500)
    @Column(name = "callback_url", length = 500)
    private String callbackUrl;

    @Size(max = 500)
    @Column(name = "description", length = 500)
    private String description;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_user_id")
    private User approvedBy;

    @Size(max = 500)
    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    protected Payment() {
    }

    public Payment(User user, BigDecimal amount, String description, String gateway) {
        this.user = user;
        this.amount = amount;
        this.description = description;
        this.gateway = gateway;
    }

    public void applyGatewayInit(String authority, String gatewayReference, String callbackUrl) {
        this.authority = authority;
        this.gatewayReference = gatewayReference;
        this.callbackUrl = callbackUrl;
    }

    public void approve(User approvedBy, String gatewayReference, Instant paidAt) {
        this.status = PaymentStatus.APPROVED;
        this.approvedBy = approvedBy;
        this.gatewayReference = gatewayReference;
        this.paidAt = paidAt;
        this.rejectionReason = null;
    }

    public void reject(String reason) {
        this.status = PaymentStatus.REJECTED;
        this.rejectionReason = reason;
    }

    public void cancel() { this.status = PaymentStatus.CANCELED; }
    public void expire() { this.status = PaymentStatus.EXPIRED; }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public PaymentStatus getStatus() { return status; }
    public String getGateway() { return gateway; }
    public String getGatewayReference() { return gatewayReference; }
    public String getAuthority() { return authority; }
    public String getCallbackUrl() { return callbackUrl; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getPaidAt() { return paidAt; }
    public User getApprovedBy() { return approvedBy; }
    public String getRejectionReason() { return rejectionReason; }
}

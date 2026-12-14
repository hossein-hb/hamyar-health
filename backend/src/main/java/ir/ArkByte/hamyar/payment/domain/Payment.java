package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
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
    @Column(name = "status", nullable = false, length = 20)
    private PaymentStatus status = PaymentStatus.PENDING;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 20, updatable = false)
    private PaymentPurpose purpose = PaymentPurpose.WALLET_TOP_UP;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "funding_source", nullable = false, length = 12, updatable = false)
    private PaymentFundingSource fundingSource = PaymentFundingSource.GATEWAY;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id", updatable = false)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id", updatable = false)
    private Doctor doctor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "commission_policy_id", updatable = false)
    private CommissionPolicy commissionPolicy;

    @Column(name = "commission_rate", precision = 5, scale = 2, updatable = false)
    private BigDecimal commissionRate;

    @Column(name = "doctor_allocation_amount", precision = 19, scale = 2, updatable = false)
    private BigDecimal doctorAllocationAmount;

    @Column(name = "hamyar_commission_amount", precision = 19, scale = 2, updatable = false)
    private BigDecimal hamyarCommissionAmount;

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

    @NotNull
    @Column(name = "amount_refunded", nullable = false, precision = 19, scale = 2)
    private BigDecimal amountRefunded = BigDecimal.ZERO.setScale(2);

    @NotNull
    @Column(name = "refund_reserved_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal refundReservedAmount = BigDecimal.ZERO.setScale(2);

    @NotNull
    @Column(name = "captured_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal capturedAmount = BigDecimal.ZERO.setScale(2);

    protected Payment() {
    }

    public Payment(User user, BigDecimal amount, String description, String gateway) {
        this.user = user;
        this.amount = amount;
        this.description = description;
        this.gateway = gateway;
    }

    public Payment(User user, BigDecimal amount, String description, String gateway,
                   Appointment appointment, Doctor doctor, CommissionPolicy commissionPolicy,
                   BigDecimal commissionRate, BigDecimal doctorAllocationAmount,
                   BigDecimal hamyarCommissionAmount) {
        this(user, amount, description, gateway, appointment, doctor, commissionPolicy,
                commissionRate, doctorAllocationAmount, hamyarCommissionAmount,
                PaymentFundingSource.GATEWAY);
    }

    public Payment(User user, BigDecimal amount, String description, String gateway,
                   Appointment appointment, Doctor doctor, CommissionPolicy commissionPolicy,
                   BigDecimal commissionRate, BigDecimal doctorAllocationAmount,
                   BigDecimal hamyarCommissionAmount, PaymentFundingSource fundingSource) {
        this(user, amount, description, gateway);
        this.purpose = PaymentPurpose.APPOINTMENT;
        this.fundingSource = fundingSource;
        this.appointment = appointment;
        this.doctor = doctor;
        this.commissionPolicy = commissionPolicy;
        this.commissionRate = commissionRate;
        this.doctorAllocationAmount = doctorAllocationAmount;
        this.hamyarCommissionAmount = hamyarCommissionAmount;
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
        this.capturedAmount = amount;
        this.rejectionReason = null;
    }

    public void reject(String reason) {
        this.status = PaymentStatus.REJECTED;
        this.rejectionReason = reason;
    }

    public void cancel() { this.status = PaymentStatus.CANCELED; }
    public void expire() { this.status = PaymentStatus.EXPIRED; }

    public void reserveRefund(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0
                || amountRefunded.add(refundReservedAmount).add(amount).compareTo(capturedAmount) > 0) {
            throw new IllegalArgumentException("Refund reservation exceeds the collected payment amount");
        }
        refundReservedAmount = refundReservedAmount.add(amount);
    }

    public void completeRefund(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || refundReservedAmount.compareTo(amount) < 0) {
            throw new IllegalArgumentException("Refund completion has no matching reservation");
        }
        refundReservedAmount = refundReservedAmount.subtract(amount);
        amountRefunded = amountRefunded.add(amount);
        status = amountRefunded.compareTo(this.amount) == 0
                ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
    }

    public BigDecimal getCapturedAmount() { return capturedAmount; }
    public BigDecimal getAmountRefunded() { return amountRefunded; }
    public BigDecimal getRefundReservedAmount() { return refundReservedAmount; }
    public BigDecimal getRefundableAmount() { return capturedAmount.subtract(amountRefunded).subtract(refundReservedAmount); }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public PaymentStatus getStatus() { return status; }
    public PaymentPurpose getPurpose() { return purpose; }
    public PaymentFundingSource getFundingSource() { return fundingSource; }
    public Appointment getAppointment() { return appointment; }
    public Doctor getDoctor() { return doctor; }
    public CommissionPolicy getCommissionPolicy() { return commissionPolicy; }
    public BigDecimal getCommissionRate() { return commissionRate; }
    public BigDecimal getDoctorAllocationAmount() { return doctorAllocationAmount; }
    public BigDecimal getHamyarCommissionAmount() { return hamyarCommissionAmount; }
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

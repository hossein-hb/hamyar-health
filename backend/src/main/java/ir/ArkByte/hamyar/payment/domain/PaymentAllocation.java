package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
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
import org.hibernate.annotations.CreationTimestamp;

/** Immutable allocation snapshot created only after successful payment verification. */
@Entity
@Table(name = "payment_allocations")
public class PaymentAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private Payment payment;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false, updatable = false)
    private Appointment appointment;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "doctor_id", nullable = false, updatable = false)
    private Doctor doctor;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "commission_policy_id", nullable = false, updatable = false)
    private CommissionPolicy commissionPolicy;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "allocation_type", nullable = false, length = 24, updatable = false)
    private PaymentAllocationType allocationType;

    @NotNull
    @Column(nullable = false, precision = 5, scale = 2, updatable = false)
    private BigDecimal rate;

    @NotNull
    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @NotNull
    @Column(nullable = false, length = 3, updatable = false)
    private String currency = "IRT";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PaymentAllocation() {
    }

    public PaymentAllocation(Payment payment, Appointment appointment, Doctor doctor,
                             CommissionPolicy commissionPolicy, PaymentAllocationType allocationType,
                             BigDecimal rate, BigDecimal amount) {
        this.payment = payment;
        this.appointment = appointment;
        this.doctor = doctor;
        this.commissionPolicy = commissionPolicy;
        this.allocationType = allocationType;
        this.rate = rate;
        this.amount = amount;
    }

    public Long getId() { return id; }
    public Payment getPayment() { return payment; }
    public Appointment getAppointment() { return appointment; }
    public Doctor getDoctor() { return doctor; }
    public CommissionPolicy getCommissionPolicy() { return commissionPolicy; }
    public PaymentAllocationType getAllocationType() { return allocationType; }
    public BigDecimal getRate() { return rate; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public Instant getCreatedAt() { return createdAt; }
}

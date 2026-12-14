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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;

/** Immutable cancellation decision and policy snapshot. */
@Entity
@Table(name = "appointment_cancellations")
public class AppointmentCancellation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true, updatable = false)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id", updatable = false)
    private Payment payment;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, length = 10, updatable = false)
    private CancellationActor actorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id", updatable = false)
    private User actorUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "policy_id", updatable = false)
    private CancellationPolicy policy;

    @Column(name = "policy_version", updatable = false)
    private Long policyVersion;

    @Column(name = "selected_rule_minutes", updatable = false)
    private Integer selectedRuleMinutes;

    @Column(name = "patient_penalty_rate", precision = 5, scale = 2, updatable = false)
    private BigDecimal patientPenaltyRate;

    @NotNull
    @Column(name = "patient_penalty_amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal patientPenaltyAmount = moneyZero();

    @Column(name = "doctor_penalty_rate", precision = 5, scale = 2, updatable = false)
    private BigDecimal doctorPenaltyRate;

    @NotNull
    @Column(name = "doctor_penalty_amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal doctorPenaltyAmount = moneyZero();

    @NotNull
    @Column(name = "hamyar_share_rate", nullable = false, precision = 5, scale = 2, updatable = false)
    private BigDecimal hamyarShareRate = new BigDecimal("30.00");

    @NotNull
    @Column(name = "doctor_share_rate", nullable = false, precision = 5, scale = 2, updatable = false)
    private BigDecimal doctorShareRate = new BigDecimal("70.00");

    @NotNull
    @Column(name = "hamyar_penalty_amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal hamyarPenaltyAmount = moneyZero();

    @NotNull
    @Column(name = "doctor_penalty_share_amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal doctorPenaltyShareAmount = moneyZero();

    @NotNull
    @Column(name = "refundable_amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal refundableAmount = moneyZero();

    @NotNull
    @Column(nullable = false, updatable = false)
    private boolean exempted;

    @Size(max = 500)
    @Column(name = "exemption_reason", length = 500, updatable = false)
    private String exemptionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_admin_user_id", updatable = false)
    private User approvedByAdmin;

    @Column(name = "exempted_at", updatable = false)
    private Instant exemptedAt;

    @NotNull
    @Column(nullable = false, length = 3, updatable = false)
    private String currency = "IRT";

    @Size(max = 500)
    @Column(length = 500, updatable = false)
    private String reason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AppointmentCancellation() { }

    public AppointmentCancellation(Appointment appointment, Payment payment, CancellationActor actorType,
                                   User actorUser, CancellationPolicy policy, Integer selectedRuleMinutes,
                                   BigDecimal patientPenaltyRate, BigDecimal patientPenaltyAmount,
                                   BigDecimal doctorPenaltyRate, BigDecimal doctorPenaltyAmount,
                                   BigDecimal hamyarShareRate, BigDecimal doctorShareRate,
                                   BigDecimal hamyarPenaltyAmount, BigDecimal doctorPenaltyShareAmount,
                                   BigDecimal refundableAmount, String reason, User approvedByAdmin,
                                   String exemptionReason, Instant exemptedAt) {
        this.appointment = appointment;
        this.payment = payment;
        this.actorType = actorType;
        this.actorUser = actorUser;
        this.policy = policy;
        this.policyVersion = policy == null ? null : policy.getVersion();
        this.selectedRuleMinutes = selectedRuleMinutes;
        this.patientPenaltyRate = patientPenaltyRate;
        this.patientPenaltyAmount = patientPenaltyAmount;
        this.doctorPenaltyRate = doctorPenaltyRate;
        this.doctorPenaltyAmount = doctorPenaltyAmount;
        this.hamyarShareRate = hamyarShareRate;
        this.doctorShareRate = doctorShareRate;
        this.hamyarPenaltyAmount = hamyarPenaltyAmount;
        this.doctorPenaltyShareAmount = doctorPenaltyShareAmount;
        this.refundableAmount = refundableAmount;
        this.reason = reason;
        this.exempted = approvedByAdmin != null;
        this.approvedByAdmin = approvedByAdmin;
        this.exemptionReason = exemptionReason;
        this.exemptedAt = exemptedAt;
    }

    private static BigDecimal moneyZero() { return new BigDecimal("0.00"); }
    public Long getId() { return id; }
    public Appointment getAppointment() { return appointment; }
    public Payment getPayment() { return payment; }
    public CancellationActor getActorType() { return actorType; }
    public User getActorUser() { return actorUser; }
    public CancellationPolicy getPolicy() { return policy; }
    public Long getPolicyVersion() { return policyVersion; }
    public Integer getSelectedRuleMinutes() { return selectedRuleMinutes; }
    public BigDecimal getPatientPenaltyRate() { return patientPenaltyRate; }
    public BigDecimal getPatientPenaltyAmount() { return patientPenaltyAmount; }
    public BigDecimal getDoctorPenaltyRate() { return doctorPenaltyRate; }
    public BigDecimal getDoctorPenaltyAmount() { return doctorPenaltyAmount; }
    public BigDecimal getHamyarShareRate() { return hamyarShareRate; }
    public BigDecimal getDoctorShareRate() { return doctorShareRate; }
    public BigDecimal getHamyarPenaltyAmount() { return hamyarPenaltyAmount; }
    public BigDecimal getDoctorPenaltyShareAmount() { return doctorPenaltyShareAmount; }
    public BigDecimal getRefundableAmount() { return refundableAmount; }
    public boolean isExempted() { return exempted; }
    public String getExemptionReason() { return exemptionReason; }
    public User getApprovedByAdmin() { return approvedByAdmin; }
    public Instant getExemptedAt() { return exemptedAt; }
    public String getCurrency() { return currency; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}

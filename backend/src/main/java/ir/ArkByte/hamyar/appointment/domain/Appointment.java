package ir.ArkByte.hamyar.appointment.domain;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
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
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Booking of one availability slot by a patient; table {@code appointments}.
 */
@Entity
@Table(name = "appointments")
@Getter
@Setter
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE RESTRICT
    @JoinColumn(name = "patient_id", nullable = false)
    private User patient;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE RESTRICT
    @JoinColumn(name = "doctor_id", nullable = false)
    private Doctor doctor;

    // DB composite FK (slot_id, doctor_id, start_at, end_at) forces these to equal the slot's values;
    // the service must copy them from the slot.
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE RESTRICT
    @JoinColumn(name = "slot_id", nullable = false)
    private AvailabilitySlot slot;

    @NotNull
    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @NotNull
    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    /** Immutable booking-time GROSS price payable by the patient; null only for legacy/unpriced appointments. */
    @Column(name = "price_amount", precision = 19, scale = 2, updatable = false)
    private java.math.BigDecimal priceAmount;

    @Column(name = "price_currency", nullable = false, length = 3, updatable = false)
    private String priceCurrency = "IRT";

    /** Immutable doctor NET share (configured fee); null only for legacy appointments. */
    @Column(name = "doctor_net_amount", precision = 19, scale = 2, updatable = false)
    private java.math.BigDecimal doctorNetAmount;

    /** Immutable platform commission added on top of the doctor NET fee; null for legacy appointments. */
    @Column(name = "commission_amount", precision = 19, scale = 2, updatable = false)
    private java.math.BigDecimal commissionAmount;

    /** Immutable commission rate applied to the doctor NET fee; null for legacy appointments. */
    @Column(name = "commission_rate", precision = 5, scale = 2, updatable = false)
    private java.math.BigDecimal commissionRate;

    /** Immutable commission policy version captured at booking time; null for legacy appointments. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "commission_policy_id", updatable = false)
    private CommissionPolicy commissionPolicy;

    /** Deadline by which a PENDING_PAYMENT appointment must be paid; null for legacy/paid states. */
    @Column(name = "payment_expires_at")
    private Instant paymentExpiresAt;

    /** When the patient was told that this unpaid hold expired; null until the notification is sent. */
    @Column(name = "payment_expiry_notified_at")
    private Instant paymentExpiryNotifiedAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "session_type_code", nullable = false, length = 10)
    private ConsultationType sessionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private AppointmentStatus status = AppointmentStatus.PENDING;   // DB default PENDING

    @Size(max = 500)
    @Column(name = "reason", length = 500)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY) // DB: ON DELETE SET NULL
    @JoinColumn(name = "assessment_id")
    private AiAssessment assessment;

    @Column(name = "share_summary_with_doctor", nullable = false)
    private boolean shareSummaryWithDoctor = false;                // DB default FALSE

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @ManyToOne(fetch = FetchType.LAZY) // DB: ON DELETE RESTRICT
    @JoinColumn(name = "cancelled_by_user_id")
    private User cancelledBy;

    @Size(max = 255)
    @Column(name = "cancellation_reason", length = 255)
    private String cancellationReason;

    @ManyToOne(fetch = FetchType.LAZY) // DB: ON DELETE RESTRICT
    @JoinColumn(name = "rescheduled_from_id")
    private Appointment rescheduledFrom;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Optimistic lock: cancel and reschedule racing each other end in a 409, not a silent win. */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Appointment() {
    }

    public Appointment(User patient, Doctor doctor, AvailabilitySlot slot, Instant startAt, Instant endAt,
                       ConsultationType sessionType) {
        this.patient = patient;
        this.doctor = doctor;
        this.slot = slot;
        this.startAt = startAt;
        this.endAt = endAt;
        this.sessionType = sessionType;
    }

    public java.math.BigDecimal getPriceAmount() { return priceAmount; }
    public String getPriceCurrency() { return priceCurrency; }

    /** Legacy price-only snapshot; new bookings use {@link #snapshotFinancials} instead. */
    public void snapshotPrice(java.math.BigDecimal amount) {
        this.priceAmount = amount;
        this.priceCurrency = "IRT";
    }

    /**
     * Captures the immutable booking-time financial terms: GROSS patient price = doctor NET +
     * platform commission.
     */
    public void snapshotFinancials(java.math.BigDecimal grossAmount,
                                   java.math.BigDecimal doctorNet,
                                   java.math.BigDecimal commission,
                                   java.math.BigDecimal rate,
                                   CommissionPolicy policy) {
        this.priceAmount = grossAmount;
        this.priceCurrency = "IRT";
        this.doctorNetAmount = doctorNet;
        this.commissionAmount = commission;
        this.commissionRate = rate;
        this.commissionPolicy = policy;
    }

    /** Whether this appointment has the complete immutable financial snapshot. */
    public boolean hasFinancialSnapshot() {
        return priceAmount != null && doctorNetAmount != null && commissionAmount != null
                && commissionRate != null && commissionPolicy != null;
    }

    /** Moves an unpaid reservation to CONFIRMED after a verified payment. */
    public void confirmAfterPayment() {
        requirePendingPayment();
        this.status = AppointmentStatus.CONFIRMED;
        this.paymentExpiresAt = null;
    }

    /** Expires an unpaid reservation once its payment window has passed. */
    public void expire() {
        requirePendingPayment();
        this.status = AppointmentStatus.EXPIRED;
    }

    /** Cancels an unpaid reservation from PENDING_PAYMENT, recording the actor and reason. */
    public void cancelFromPendingPayment(Instant now, User cancelledBy, String reason) {
        requirePendingPayment();
        if (now == null) {
            throw new IllegalArgumentException("now is required");
        }
        this.status = AppointmentStatus.CANCELLED;
        this.cancelledAt = now;
        this.cancelledBy = cancelledBy;
        this.cancellationReason = reason;
    }

    /** Whether the appointment is still awaiting payment and its deadline has not been reached. */
    public boolean isPaymentWindowOpen(Instant now) {
        return status == AppointmentStatus.PENDING_PAYMENT
                && paymentExpiresAt != null
                && now != null
                && now.isBefore(paymentExpiresAt);
    }

    private void requirePendingPayment() {
        if (status != AppointmentStatus.PENDING_PAYMENT) {
            throw ConflictException.invalidState("این نوبت در وضعیت انتظار پرداخت نیست");
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Appointment other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Appointment{id=" + id + ", startAt=" + startAt + ", status=" + status + "}";
    }
































}

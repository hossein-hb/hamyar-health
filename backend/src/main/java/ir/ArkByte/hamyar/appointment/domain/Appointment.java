package ir.ArkByte.hamyar.appointment.domain;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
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

    /** Immutable booking-time consultation price; null only for legacy/unpriced appointments. */
    @Column(name = "price_amount", precision = 19, scale = 2, updatable = false)
    private java.math.BigDecimal priceAmount;

    @Column(name = "price_currency", nullable = false, length = 3, updatable = false)
    private String priceCurrency = "IRT";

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

    public void snapshotPrice(java.math.BigDecimal amount) {
        this.priceAmount = amount;
        this.priceCurrency = "IRT";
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

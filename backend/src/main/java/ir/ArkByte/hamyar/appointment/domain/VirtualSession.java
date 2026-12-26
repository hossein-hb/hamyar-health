package ir.ArkByte.hamyar.appointment.domain;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Lifecycle record of a virtual visit (one per VIRTUAL appointment); table {@code virtual_sessions}.
 */
@Entity
@Table(name = "virtual_sessions")
@DynamicUpdate
@Getter
@Setter
public class VirtualSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true) // DB: ON DELETE RESTRICT
    private Appointment appointment;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Size(max = 500)
    @Column(name = "recording_url", length = 500)      // reserved: must stay NULL
    private String recordingUrl;

    /** Persisted shared fallback link (Google Meet); nullable, stored with its expiration. */
    @Size(max = 500)
    @Column(name = "fallback_link_url", length = 500)
    private String fallbackLinkUrl;

    /** Instant after which the fallback link is no longer returned; nullable, paired with the URL. */
    @Column(name = "fallback_link_expires_at")
    private Instant fallbackLinkExpiresAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private VirtualSessionStatus status = VirtualSessionStatus.SCHEDULED;   // DB default SCHEDULED

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected VirtualSession() {
    }

    public VirtualSession(Appointment appointment) {
        this.appointment = appointment;
    }

    /**
     * Cancels the visit.
     *
     * <p>{@code ck_vsessions_times} allows the two timestamps only for {@code IN_PROGRESS} and
     * {@code COMPLETED} rows, so a cancelled visit must carry none of them - also when it was
     * already opened. Writing a time here made the database reject the row, which failed the whole
     * cancellation and reschedule transaction.</p>
     */
    public void cancel() {
        this.status = VirtualSessionStatus.CANCELLED;
        this.startedAt = null;
        this.endedAt = null;
    }

    /**
     * Completes the visit.
     *
     * <p>A visit that was never opened starts at its scheduled start, so a completed row always has
     * both times. The constraint also requires {@code ended_at > started_at}, so a completion in the
     * same instant as the start is pushed one millisecond past it.</p>
     *
     * @param endedAt        the completion instant
     * @param scheduledStart the start of the appointment, used when the visit was never opened
     */
    public void complete(Instant endedAt, Instant scheduledStart) {
        Instant start = this.startedAt != null ? this.startedAt : scheduledStart;
        this.startedAt = start != null ? start : endedAt;
        this.endedAt = endedAt.isAfter(this.startedAt) ? endedAt : this.startedAt.plusMillis(1);
        this.status = VirtualSessionStatus.COMPLETED;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof VirtualSession other)) {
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
        return "VirtualSession{id=" + id + ", status=" + status + "}";
    }













}

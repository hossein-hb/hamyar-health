package ir.ArkByte.hamyar.reminder.domain;

import lombok.Getter;
import lombok.Setter;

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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Reminder of one doctor appointment, owned by the patient; table {@code reminders}.
 *
 * <p>A reminder is never created by the user: the booking flow creates it, re-times it whenever the
 * appointment moves and cancels it with the appointment. It fires at {@code startAt - leadTime},
 * where the lead time is the reminder's own value or, when that is {@code null}, the user's
 * preference.</p>
 */
@Entity
@Table(name = "reminders")
@Getter
@Setter
public class Reminder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE CASCADE
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE CASCADE
    @JoinColumn(name = "appointment_id", nullable = false)
    private Appointment appointment;

    @NotBlank
    @Size(max = 150)
    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @NotNull
    @Column(name = "remind_at", nullable = false)
    private Instant remindAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private ReminderType reminderType = ReminderType.APPOINTMENT;      // DB default APPOINTMENT

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private ReminderStatus status = ReminderStatus.CONFIRMED;          // DB default CONFIRMED

    /**
     * Minutes before the appointment at which this reminder fires. {@code null} means "use the
     * user's own {@code reminderLeadTimeMinutes}", which is also what a later change of that
     * preference realigns.
     */
    @Column(name = "lead_time_minutes")
    private Integer leadTimeMinutes;

    /**
     * When the due notification of the current occurrence went out; {@code null} means "not sent
     * yet". It is cleared whenever the occurrence moves, so the new time notifies again.
     */
    @Column(name = "notification_sent_at")
    private Instant notificationSentAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Reminder() {
    }

    public Reminder(User user, String title) {
        this.user = user;
        this.title = title;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Reminder other)) {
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
        return "Reminder{id=" + id + ", title=" + title + ", status=" + status + "}";
    }

    /** Records that the notification of the current occurrence has been dispatched. */
    public void markNotificationSent(Instant sentAt) {
        this.notificationSentAt = sentAt;
    }

    /** Re-arms the reminder after its occurrence moved (reschedule or a new lead time). */
    public void clearNotificationSent() {
        this.notificationSentAt = null;
    }
}

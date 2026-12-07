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
 * appointment moves and cancels it with the appointment. It fires at
 * {@code startAt - (remindBeforeHours * 60 + remindBeforeMinutes)}, where the offset is the
 * reminder's own value or, when that is {@code null}, the user's preference.</p>
 *
 * <p>{@code active} is the user's switch: an inactive reminder keeps its configured time but the
 * dispatcher never sends for it.</p>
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
     * preference realigns. It mirrors {@code remindBeforeHours * 60 + remindBeforeMinutes} whenever
     * the user set the offset of this reminder.
     */
    @Column(name = "lead_time_minutes")
    private Integer leadTimeMinutes;

    /** The user's on/off switch; an inactive reminder is never dispatched. */
    @Column(name = "is_active", nullable = false)
    private boolean active = true;                                     // DB default TRUE

    /** Hours of the offset before the appointment start (0…24). */
    @Column(name = "remind_before_hours", nullable = false)
    private int remindBeforeHours = 1;                                 // DB default 1

    /** Minute part of the offset, added to the hours (0…59). */
    @Column(name = "remind_before_minutes", nullable = false)
    private int remindBeforeMinutes = 0;                               // DB default 0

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

    /** Total offset before the appointment: {@code hours * 60 + minutes}. */
    public int remindBeforeTotalMinutes() {
        return remindBeforeHours * 60 + remindBeforeMinutes;
    }

    /**
     * Splits a total offset into the stored hours + minutes pair (the minutes stay 0…59), so the two
     * columns and {@code leadTimeMinutes} can never disagree.
     */
    public void applyRemindBefore(int totalMinutes) {
        this.remindBeforeHours = totalMinutes / 60;
        this.remindBeforeMinutes = totalMinutes % 60;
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

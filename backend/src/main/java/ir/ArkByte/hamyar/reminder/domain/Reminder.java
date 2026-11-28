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
 * Reminder owned by a user, including unconfirmed AI drafts; table {@code reminders}.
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

    @ManyToOne(fetch = FetchType.LAZY) // DB: ON DELETE CASCADE
    @JoinColumn(name = "appointment_id")
    private Appointment appointment;

    @NotBlank
    @Size(max = 150)
    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "remind_at")                        // NULL only for unconfirmed AI drafts
    private Instant remindAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private ReminderType reminderType = ReminderType.PREPARATION;      // DB default PREPARATION

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private ReminderStatus status = ReminderStatus.CONFIRMED;           // DB default CONFIRMED

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 15)
    private ReminderSource source = ReminderSource.USER;                // v3 domain replaces MANUAL

    @Column(name = "original_text", columnDefinition = "text")
    private String originalText;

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

    /** Re-arms the reminder after its occurrence moved (edit, snooze, reschedule). */
    public void clearNotificationSent() {
        this.notificationSentAt = null;
    }







}

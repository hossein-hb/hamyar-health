package ir.ArkByte.hamyar.reminder.domain;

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
import org.hibernate.annotations.CreationTimestamp;

/**
 * Append-only DONE, SNOOZE or DISMISS history of a reminder; table {@code reminder_actions}.
 */
@Entity
@Table(name = "reminder_actions")
public class ReminderAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    // The database enforces with a composite FK (reminder_id, user_id) that the actor owns the reminder.
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE CASCADE
    @JoinColumn(name = "reminder_id", nullable = false)
    private Reminder reminder;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE CASCADE
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 10)
    private ReminderActionType action;

    @CreationTimestamp
    @Column(name = "acted_at", nullable = false, updatable = false)
    private Instant actedAt;

    protected ReminderAction() {
    }

    public ReminderAction(Reminder reminder, User user, ReminderActionType action) {
        this.reminder = reminder;
        this.user = user;
        this.action = action;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ReminderAction other)) {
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
        return "ReminderAction{id=" + id + ", action=" + action + "}";
    }

    public Long getId() {
        return id;
    }

    public Reminder getReminder() {
        return reminder;
    }

    public void setReminder(Reminder reminder) {
        this.reminder = reminder;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public ReminderActionType getAction() {
        return action;
    }

    public void setAction(ReminderActionType action) {
        this.action = action;
    }

    public Instant getActedAt() {
        return actedAt;
    }
}

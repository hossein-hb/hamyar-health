package ir.ArkByte.hamyar.notification.domain;

import java.time.Instant;

import ir.ArkByte.hamyar.reminder.domain.Reminder;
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

/**
 * Append-style log of outbound email attempts to family contacts; table
 * {@code notification_deliveries}.
 *
 * <p>One row per attempt. The reminder link is optional: verification, test and appointment
 * messages have no reminder, and their type is stored in {@link #notificationType} instead.</p>
 */
@Entity
@Table(name = "notification_deliveries")
public class NotificationDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY) // DB: ON DELETE CASCADE; null for non-reminder messages
    @JoinColumn(name = "reminder_id")
    private Reminder reminder;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE CASCADE
    @JoinColumn(name = "family_contact_id", nullable = false)
    private FamilyContact familyContact;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 10)
    private NotificationChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private DeliveryStatus status = DeliveryStatus.PENDING;   // DB default PENDING

    @Column(name = "attempt_count", nullable = false)
    private Integer attemptCount = 0;                          // DB default 0

    @Size(max = 255)
    @Column(name = "status_reason", length = 255)
    private String statusReason;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 30)
    private DeliveryType notificationType = DeliveryType.REMINDER;

    @Size(max = 254)
    @Column(name = "recipient_email", length = 254)
    private String recipientEmail;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected NotificationDelivery() {
    }

    public NotificationDelivery(Reminder reminder, FamilyContact familyContact,
                                NotificationChannel channel) {
        this.reminder = reminder;
        this.familyContact = familyContact;
        this.channel = channel;
    }

    /** A message that is not tied to a reminder (verification, test, appointment events). */
    public NotificationDelivery(FamilyContact familyContact, DeliveryType notificationType) {
        this.familyContact = familyContact;
        this.channel = NotificationChannel.EMAIL;
        this.notificationType = notificationType;
        this.recipientEmail = familyContact.getEmail();
    }

    /** Records one attempt: success or a reason, bumping the counter and the timestamp. */
    public void recordAttempt(boolean sent, String reason, Instant now) {
        this.attemptCount = this.attemptCount == null ? 1 : this.attemptCount + 1;
        this.lastAttemptAt = now;
        this.status = sent ? DeliveryStatus.SENT : DeliveryStatus.FAILED;
        this.statusReason = reason;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof NotificationDelivery other)) {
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
        return "NotificationDelivery{id=" + id + ", status=" + status + "}";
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

    public FamilyContact getFamilyContact() {
        return familyContact;
    }

    public void setFamilyContact(FamilyContact familyContact) {
        this.familyContact = familyContact;
    }

    public NotificationChannel getChannel() {
        return channel;
    }

    public void setChannel(NotificationChannel channel) {
        this.channel = channel;
    }

    public DeliveryStatus getStatus() {
        return status;
    }

    public void setStatus(DeliveryStatus status) {
        this.status = status;
    }

    public Integer getAttemptCount() {
        return attemptCount;
    }

    public void setAttemptCount(Integer attemptCount) {
        this.attemptCount = attemptCount;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public void setStatusReason(String statusReason) {
        this.statusReason = statusReason;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public void setLastAttemptAt(Instant lastAttemptAt) {
        this.lastAttemptAt = lastAttemptAt;
    }

    public DeliveryType getNotificationType() {
        return notificationType;
    }

    public void setNotificationType(DeliveryType notificationType) {
        this.notificationType = notificationType;
    }

    public String getRecipientEmail() {
        return recipientEmail;
    }

    public void setRecipientEmail(String recipientEmail) {
        this.recipientEmail = recipientEmail;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

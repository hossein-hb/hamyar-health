package ir.ArkByte.hamyar.notification.domain;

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
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Consent and delivery preferences of one family contact (1:1); table {@code notification_settings}.
 */
@Entity
@Table(name = "notification_settings")
public class NotificationSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "family_contact_id", nullable = false, unique = true) // DB: ON DELETE CASCADE
    private FamilyContact familyContact;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 10)
    private NotificationChannel channel;

    @Column(name = "is_enabled", nullable = false)
    private boolean isEnabled = false;                 // DB default FALSE

    @Column(name = "consent_given", nullable = false)
    private boolean consentGiven = false;              // DB default FALSE

    @Column(name = "consent_given_at")
    private Instant consentGivenAt;

    @Column(name = "consent_revoked_at")
    private Instant consentRevokedAt;

    @Column(name = "notify_reminders", nullable = false)
    private boolean notifyReminders = false;           // DB default FALSE

    @Column(name = "notify_appointments", nullable = false)
    private boolean notifyAppointments = false;        // DB default FALSE

    @Column(name = "include_details", nullable = false)
    private boolean includeDetails = false;            // DB default FALSE

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationSetting() {
    }

    public NotificationSetting(FamilyContact familyContact, NotificationChannel channel) {
        this.familyContact = familyContact;
        this.channel = channel;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof NotificationSetting other)) {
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
        return "NotificationSetting{id=" + id + ", channel=" + channel + ", isEnabled=" + isEnabled + "}";
    }

    public Long getId() {
        return id;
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

    public boolean isEnabled() {
        return isEnabled;
    }

    public void setEnabled(boolean isEnabled) {
        this.isEnabled = isEnabled;
    }

    public boolean isConsentGiven() {
        return consentGiven;
    }

    public void setConsentGiven(boolean consentGiven) {
        this.consentGiven = consentGiven;
    }

    public Instant getConsentGivenAt() {
        return consentGivenAt;
    }

    public void setConsentGivenAt(Instant consentGivenAt) {
        this.consentGivenAt = consentGivenAt;
    }

    public Instant getConsentRevokedAt() {
        return consentRevokedAt;
    }

    public void setConsentRevokedAt(Instant consentRevokedAt) {
        this.consentRevokedAt = consentRevokedAt;
    }

    public boolean isNotifyReminders() {
        return notifyReminders;
    }

    public void setNotifyReminders(boolean notifyReminders) {
        this.notifyReminders = notifyReminders;
    }

    public boolean isNotifyAppointments() {
        return notifyAppointments;
    }

    public void setNotifyAppointments(boolean notifyAppointments) {
        this.notifyAppointments = notifyAppointments;
    }

    public boolean isIncludeDetails() {
        return includeDetails;
    }

    public void setIncludeDetails(boolean includeDetails) {
        this.includeDetails = includeDetails;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

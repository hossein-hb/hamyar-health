package ir.ArkByte.hamyar.user.domain;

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
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * UI and accessibility preferences of one user (1:1); table {@code user_preferences}.
 */
@Entity
@Table(name = "user_preferences")
@Getter
@Setter
public class UserPreference {

    /** Default time before an appointment at which its reminder fires (one hour). */
    public static final int DEFAULT_REMINDER_LEAD_TIME_MINUTES = 60;
    /** Lower bound: five minutes before the visit is the shortest useful lead time. */
    public static final int MIN_REMINDER_LEAD_TIME_MINUTES = 5;
    /** Upper bound: one day before the visit. */
    public static final int MAX_REMINDER_LEAD_TIME_MINUTES = 1440;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true) // DB: ON DELETE CASCADE
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "font_size", nullable = false, length = 10)
    private FontSize fontSize = FontSize.MEDIUM;       // DB default MEDIUM

    @Column(name = "simple_mode", nullable = false)
    private boolean simpleMode = false;                // DB default FALSE

    @Column(name = "voice_enabled", nullable = false)
    private boolean voiceEnabled = true;              // DB default TRUE

    @Column(name = "high_contrast", nullable = false)
    private boolean highContrast = false;             // DB default FALSE

    /** Minutes before an appointment at which the user wants the reminder notification. */
    @Column(name = "reminder_lead_time_minutes", nullable = false)
    private Integer reminderLeadTimeMinutes = DEFAULT_REMINDER_LEAD_TIME_MINUTES;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserPreference() {
    }

    public UserPreference(User user) {
        this.user = user;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof UserPreference other)) {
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
        return "UserPreference{id=" + id + ", fontSize=" + fontSize + "}";
    }















}

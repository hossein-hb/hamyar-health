package ir.ArkByte.hamyar.notification.domain;

import java.time.Clock;
import java.time.Duration;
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
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Family or caregiver contact record owned by a user, with no login of its own; table
 * {@code family_contacts}.
 *
 * <p>Email is the only delivery channel of the product, so it is mandatory. The contact itself must
 * confirm the address with a one-time token before anything but the verification message may be
 * sent to it (phase 4).</p>
 */
@Entity
@Table(name = "family_contacts")
public class FamilyContact {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false) // DB: ON DELETE CASCADE
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @NotBlank
    @Size(max = 120)
    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Size(max = 40)
    @Column(name = "relationship", length = 40)
    private String relationship;

    /** Kept for the contact record; never used as a delivery channel. */
    @Size(max = 20)
    @Column(name = "phone", length = 20)
    private String phone;

    @NotBlank
    @Email
    @Size(max = 254)
    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20)
    private FamilyContactVerificationStatus verificationStatus =
            FamilyContactVerificationStatus.PENDING_VERIFICATION; // DB default PENDING_VERIFICATION

    /** SHA-256 (hex) of the single-use verification token; the token itself is never stored. */
    @Size(max = 64)
    @Column(name = "verification_token_hash", length = 64)
    private String verificationTokenHash;

    @Column(name = "verification_token_expires_at")
    private Instant verificationTokenExpiresAt;

    @Column(name = "verification_last_sent_at")
    private Instant verificationLastSentAt;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    /** SHA-256 (hex) of the long-lived opt-out token; it lets the contact stop messages. */
    @Size(max = 64)
    @Column(name = "opt_out_token_hash", length = 64)
    private String optOutTokenHash;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FamilyContact() {
    }

    public FamilyContact(User user, String fullName) {
        this.user = user;
        this.fullName = fullName;
    }

    /**
     * Stores a freshly issued verification token and arms the expiry.
     *
     * @param tokenHash SHA-256 of the token that was emailed
     * @param expiresAt end of the token's validity
     * @param now       the instant the message is sent
     */
    public void markVerificationSent(String tokenHash, Instant expiresAt, Instant now) {
        if (verificationStatus == FamilyContactVerificationStatus.VERIFIED) {
            throw new IllegalStateException("a verified contact does not need a new token");
        }
        this.verificationStatus = FamilyContactVerificationStatus.PENDING_VERIFICATION;
        this.verificationTokenHash = tokenHash;
        this.verificationTokenExpiresAt = expiresAt;
        this.verificationLastSentAt = now;
    }

    /** PENDING/EXPIRED -> VERIFIED; the used token is cleared so it cannot be replayed. */
    public void verify(Instant now) {
        if (verificationTokenHash == null) {
            throw new IllegalStateException("no verification token was issued");
        }
        this.verificationStatus = FamilyContactVerificationStatus.VERIFIED;
        this.verifiedAt = now;
        this.verificationTokenHash = null;
        this.verificationTokenExpiresAt = null;
    }

    /** Marks an expired token; the owner may then send a new one. */
    public void expireVerification() {
        if (verificationStatus == FamilyContactVerificationStatus.PENDING_VERIFICATION) {
            this.verificationStatus = FamilyContactVerificationStatus.EXPIRED;
        }
        this.verificationTokenHash = null;
        this.verificationTokenExpiresAt = null;
    }

    /** The contact (or its owner) stops all messages. */
    public void revoke() {
        this.verificationStatus = FamilyContactVerificationStatus.REVOKED;
        this.verificationTokenHash = null;
        this.verificationTokenExpiresAt = null;
        this.verifiedAt = null;
    }

    /**
     * Restarts verification: a revoked or expired contact is invited again, and a changed email
     * address never keeps the old confirmation or a stale token.
     */
    public void resetToPending() {
        this.verificationStatus = FamilyContactVerificationStatus.PENDING_VERIFICATION;
        this.verificationTokenHash = null;
        this.verificationTokenExpiresAt = null;
        this.verifiedAt = null;
    }

    public void setOptOutTokenHash(String optOutTokenHash) {
        this.optOutTokenHash = optOutTokenHash;
    }

    public boolean isVerified() {
        return verificationStatus.isVerified();
    }

    /** True when a token exists and has not expired. */
    public boolean hasUsableToken(Instant now) {
        return verificationTokenHash != null && verificationTokenExpiresAt != null
                && verificationTokenExpiresAt.isAfter(now);
    }

    /** Remaining validity of the current token, or zero. */
    public Duration tokenRemaining(Clock clock) {
        if (verificationTokenExpiresAt == null) {
            return Duration.ZERO;
        }
        Duration remaining = Duration.between(clock.instant(), verificationTokenExpiresAt);
        return remaining.isNegative() ? Duration.ZERO : remaining;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof FamilyContact other)) {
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
        return "FamilyContact{id=" + id + ", fullName=" + fullName
                + ", verificationStatus=" + verificationStatus + "}";
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getRelationship() {
        return relationship;
    }

    public void setRelationship(String relationship) {
        this.relationship = relationship;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public FamilyContactVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public void setVerificationStatus(FamilyContactVerificationStatus verificationStatus) {
        this.verificationStatus = verificationStatus;
    }

    public String getVerificationTokenHash() {
        return verificationTokenHash;
    }

    public void setVerificationTokenHash(String verificationTokenHash) {
        this.verificationTokenHash = verificationTokenHash;
    }

    public Instant getVerificationTokenExpiresAt() {
        return verificationTokenExpiresAt;
    }

    public void setVerificationTokenExpiresAt(Instant verificationTokenExpiresAt) {
        this.verificationTokenExpiresAt = verificationTokenExpiresAt;
    }

    public Instant getVerificationLastSentAt() {
        return verificationLastSentAt;
    }

    public void setVerificationLastSentAt(Instant verificationLastSentAt) {
        this.verificationLastSentAt = verificationLastSentAt;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public String getOptOutTokenHash() {
        return optOutTokenHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

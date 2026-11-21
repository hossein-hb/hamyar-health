package ir.ArkByte.hamyar.notification.domain;

/**
 * Verification state of a family contact (phase 4).
 *
 * <p>Allowed transitions are explicit and one-way per attempt:</p>
 * <pre>
 * PENDING_VERIFICATION -> VERIFIED      (the contact used the emailed token)
 * PENDING_VERIFICATION -> EXPIRED       (the token expired; a new one can be sent)
 * EXPIRED              -> PENDING_VERIFICATION (resend)
 * VERIFIED             -> REVOKED       (the contact opted out)
 * REVOKED              -> PENDING_VERIFICATION (the owner invites the contact again)
 * </pre>
 */
public enum FamilyContactVerificationStatus {
    PENDING_VERIFICATION,
    VERIFIED,
    REVOKED,
    EXPIRED;

    public boolean isVerified() {
        return this == VERIFIED;
    }

    /** Whether a message may be sent to the contact in this state. */
    public boolean mayReceiveNotifications() {
        return this == VERIFIED;
    }
}

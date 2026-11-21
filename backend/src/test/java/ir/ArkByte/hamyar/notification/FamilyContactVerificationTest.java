package ir.ArkByte.hamyar.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.notification.domain.FamilyContact;
import ir.ArkByte.hamyar.notification.domain.FamilyContactVerificationStatus;
import ir.ArkByte.hamyar.notification.domain.NotificationChannel;
import ir.ArkByte.hamyar.notification.domain.NotificationSetting;
import ir.ArkByte.hamyar.notification.mapper.NotificationMapper;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

/** Verification state machine and the consent coupling of phase 4. */
class FamilyContactVerificationTest {

    private final NotificationMapper mapper = new NotificationMapper();
    private final User owner = TestFixtures.user(42L, RoleName.ELDERLY);

    @Test
    void aFreshContactStartsUnverified() {
        FamilyContact contact = TestFixtures.contact(5L, owner);

        assertEquals(FamilyContactVerificationStatus.PENDING_VERIFICATION,
                contact.getVerificationStatus());
        assertFalse(contact.isVerified());
        assertFalse(contact.hasUsableToken(TestFixtures.NOW));
    }

    @Test
    void issuingATokenArmsTheExpiry() {
        FamilyContact contact = TestFixtures.contact(5L, owner);

        contact.markVerificationSent("hash", TestFixtures.NOW.plus(Duration.ofHours(24)),
                TestFixtures.NOW);

        assertEquals(FamilyContactVerificationStatus.PENDING_VERIFICATION,
                contact.getVerificationStatus());
        assertTrue(contact.hasUsableToken(TestFixtures.NOW));
        assertEquals(Duration.ofHours(24),
                contact.tokenRemaining(clockAt(TestFixtures.NOW)));
        assertFalse(contact.hasUsableToken(TestFixtures.NOW.plus(Duration.ofHours(25))));
    }

    @Test
    void verifyingConsumesTheToken() {
        FamilyContact contact = TestFixtures.contact(5L, owner);
        contact.markVerificationSent("hash", TestFixtures.NOW.plus(Duration.ofHours(24)),
                TestFixtures.NOW);

        contact.verify(TestFixtures.NOW);

        assertTrue(contact.isVerified());
        assertTrue(contact.getVerificationStatus().mayReceiveNotifications());
        assertEquals(TestFixtures.NOW, contact.getVerifiedAt());
        assertNull(contact.getVerificationTokenHash());
        assertFalse(contact.hasUsableToken(TestFixtures.NOW));
    }

    @Test
    void verificationWithoutAnIssuedTokenIsRejected() {
        FamilyContact contact = TestFixtures.contact(5L, owner);

        assertThrows(IllegalStateException.class, () -> contact.verify(TestFixtures.NOW));
    }

    @Test
    void expiringKeepsTheContactUnverifiedAndClearsTheToken() {
        FamilyContact contact = TestFixtures.contact(5L, owner);
        contact.markVerificationSent("hash", TestFixtures.NOW.minusSeconds(1), TestFixtures.NOW);

        contact.expireVerification();

        assertEquals(FamilyContactVerificationStatus.EXPIRED, contact.getVerificationStatus());
        assertNull(contact.getVerificationTokenHash());
        assertFalse(contact.isVerified());
    }

    @Test
    void revokingWithdrawsVerificationAndTheToken() {
        FamilyContact contact = TestFixtures.contact(5L, owner);
        contact.markVerificationSent("hash", TestFixtures.NOW.plus(Duration.ofHours(24)),
                TestFixtures.NOW);
        contact.verify(TestFixtures.NOW);

        contact.revoke();

        assertEquals(FamilyContactVerificationStatus.REVOKED, contact.getVerificationStatus());
        assertFalse(contact.isVerified());
        assertNull(contact.getVerifiedAt());
        assertNull(contact.getOptOutTokenHash());
        assertFalse(contact.getVerificationStatus().mayReceiveNotifications());
    }

    @Test
    void aChangedEmailRestartsVerificationFromScratch() {
        FamilyContact contact = TestFixtures.contact(5L, owner);
        contact.markVerificationSent("hash", TestFixtures.NOW.plus(Duration.ofHours(24)),
                TestFixtures.NOW);
        contact.verify(TestFixtures.NOW);

        contact.resetToPending();

        assertEquals(FamilyContactVerificationStatus.PENDING_VERIFICATION,
                contact.getVerificationStatus());
        assertNull(contact.getVerifiedAt());
        assertFalse(contact.hasUsableToken(TestFixtures.NOW));
    }

    @Test
    void verificationAlignsTheConsentOfAnEnabledSetting() {
        FamilyContact contact = TestFixtures.contact(5L, owner);
        NotificationSetting setting = new NotificationSetting(contact, NotificationChannel.EMAIL);
        setting.setEnabled(true);

        mapper.alignConsentAfterVerification(setting, TestFixtures.NOW);

        assertTrue(setting.isConsentGiven());
        assertEquals(TestFixtures.NOW, setting.getConsentGivenAt());
        assertNull(setting.getConsentRevokedAt());
    }

    @Test
    void verificationDoesNotGrantConsentToADisabledSetting() {
        FamilyContact contact = TestFixtures.contact(5L, owner);
        NotificationSetting setting = new NotificationSetting(contact, NotificationChannel.EMAIL);

        mapper.alignConsentAfterVerification(setting, TestFixtures.NOW);

        assertFalse(setting.isConsentGiven());
        assertNull(setting.getConsentGivenAt());
    }

    @Test
    void optingOutDisablesTheSettingAndStampsTheRevocation() {
        FamilyContact contact = TestFixtures.contact(5L, owner);
        NotificationSetting setting = TestFixtures.settings(contact);

        mapper.revokeConsent(setting, TestFixtures.NOW);

        assertFalse(setting.isEnabled());
        assertFalse(setting.isConsentGiven());
        assertEquals(TestFixtures.NOW, setting.getConsentRevokedAt());
        assertEquals(TestFixtures.CREATED, setting.getConsentGivenAt());
    }

    private static java.time.Clock clockAt(Instant instant) {
        return java.time.Clock.fixed(instant, java.time.ZoneOffset.UTC);
    }
}

package ir.ArkByte.hamyar.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.notification.api.dto.FamilyContactRequest;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationSettingsRequest;
import ir.ArkByte.hamyar.notification.api.dto.NotificationSettingsResponse;
import ir.ArkByte.hamyar.notification.api.dto.UpdateFamilyContactRequest;
import ir.ArkByte.hamyar.notification.domain.FamilyContact;
import ir.ArkByte.hamyar.notification.domain.Notification;
import ir.ArkByte.hamyar.notification.domain.NotificationChannel;
import ir.ArkByte.hamyar.notification.domain.NotificationSetting;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.mapper.NotificationMapper;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

class NotificationMapperTest {

    private final NotificationMapper mapper = new NotificationMapper();
    private final User user = TestFixtures.user(42L, RoleName.ELDERLY);

    private final NotificationSettingsRequest enabledSettings = new NotificationSettingsRequest(
            NotificationChannel.EMAIL, true, true, true, false);

    @Test
    void contactResponseEmbedsFullyPopulatedSettings() {
        FamilyContact contact = TestFixtures.contact(5L, user);
        NotificationSetting setting = TestFixtures.settings(contact);

        FamilyContactResponse response = mapper.toContactResponse(contact, setting);

        assertEquals(5L, response.id());
        assertEquals("مریم رضایی", response.fullName());
        assertNotNull(response.settings());
        assertEquals(NotificationChannel.EMAIL, response.settings().channel());
        assertTrue(response.settings().isEnabled());
        assertNotNull(response.settings().consentGivenAt());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void contactWithoutSettingsDoesNotThrow() {
        FamilyContact contact = TestFixtures.contact(5L, user);

        FamilyContactResponse response = mapper.toContactResponse(contact, null);

        assertNull(response.settings());
    }

    @Test
    void newContactFillsEveryMandatoryField() {
        FamilyContactRequest request = new FamilyContactRequest("مریم رضایی", "دختر",
                "09123334455", "maryam@example.com", enabledSettings);

        FamilyContact contact = mapper.toNewContact(request, user);

        assertSame(user, contact.getUser());
        assertEquals("مریم رضایی", contact.getFullName());
        assertEquals("دختر", contact.getRelationship());
        assertEquals("09123334455", contact.getPhone());
        assertEquals("maryam@example.com", contact.getEmail());
    }

    @Test
    void enablingAContactRecordsConsentAtTheSuppliedInstant() {
        FamilyContact contact = TestFixtures.contact(5L, user);
        NotificationSetting setting = new NotificationSetting(contact, NotificationChannel.EMAIL);

        mapper.applySettings(setting, new NotificationSettingsRequest(NotificationChannel.EMAIL,
                true, true, false, true), TestFixtures.NOW);

        assertTrue(setting.isConsentGiven());
        assertEquals(TestFixtures.NOW, setting.getConsentGivenAt());
        assertNull(setting.getConsentRevokedAt());
        assertTrue(setting.isEnabled());
        assertTrue(setting.isNotifyReminders());
        assertFalse(setting.isNotifyAppointments());
        assertTrue(setting.isIncludeDetails());
    }

    @Test
    void newSettingsStartsFromTheRequest() {
        FamilyContact contact = TestFixtures.contact(5L, user);

        NotificationSetting setting = mapper.toNewSettings(contact, enabledSettings,
                TestFixtures.NOW);

        assertSame(contact, setting.getFamilyContact());
        assertEquals(NotificationChannel.EMAIL, setting.getChannel());
        assertTrue(setting.isConsentGiven());
        assertEquals(TestFixtures.NOW, setting.getConsentGivenAt());
    }

    @Test
    void disablingAContactRevokesConsent() {
        FamilyContact contact = TestFixtures.contact(5L, user);
        NotificationSetting setting = TestFixtures.settings(contact);
        Instant revokedAt = TestFixtures.NOW.plusSeconds(60);

        mapper.applySettings(setting, new NotificationSettingsRequest(NotificationChannel.EMAIL,
                false, true, true, false), revokedAt);

        assertFalse(setting.isConsentGiven());
        assertFalse(setting.isEnabled());
        assertEquals(revokedAt, setting.getConsentRevokedAt());
        assertEquals(TestFixtures.CREATED, setting.getConsentGivenAt());
    }

    @Test
    void reEnablingKeepsTheOriginalConsentInstant() {
        FamilyContact contact = TestFixtures.contact(5L, user);
        NotificationSetting setting = TestFixtures.settings(contact);

        mapper.applySettings(setting, enabledSettings, TestFixtures.NOW);

        assertEquals(TestFixtures.CREATED, setting.getConsentGivenAt());
    }

    @Test
    void settingsResponseIsFullyPopulated() {
        NotificationSetting setting = TestFixtures.settings(TestFixtures.contact(5L, user));

        NotificationSettingsResponse response = mapper.toSettingsResponse(setting);

        assertEquals(NotificationChannel.EMAIL, response.channel());
        assertNotNull(response.consentGivenAt());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void applyContactLeavesNullComponentsUnchanged() {
        FamilyContact contact = TestFixtures.contact(5L, user);
        String fullName = contact.getFullName();
        String relationship = contact.getRelationship();
        String phone = contact.getPhone();

        mapper.applyContact(contact, new UpdateFamilyContactRequest(null, null, null, null, null));

        assertEquals(fullName, contact.getFullName());
        assertEquals(relationship, contact.getRelationship());
        assertEquals(phone, contact.getPhone());
    }

    @Test
    void applyContactChangesOnlySuppliedComponents() {
        FamilyContact contact = TestFixtures.contact(5L, user);

        mapper.applyContact(contact, new UpdateFamilyContactRequest("نام تازه", null, null,
                "new@example.com", null));

        assertEquals("نام تازه", contact.getFullName());
        assertEquals("دختر", contact.getRelationship());
        assertEquals("09123334455", contact.getPhone());
        assertEquals("new@example.com", contact.getEmail());
    }

    @Test
    void notificationResponseIsFullyPopulated() {
        Notification notification = TestFixtures.notification(3L, user);

        NotificationResponse response = mapper.toResponse(notification);

        assertEquals(3L, response.id());
        assertEquals(NotificationType.APPOINTMENT_BOOKED, response.type());
        assertTrue(response.isRead());
        assertNotNull(response.createdAt());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void mapperHoldsNoPersistenceInfrastructure() {
        TestFixtures.assertNoPersistenceFields(NotificationMapper.class);
    }
}

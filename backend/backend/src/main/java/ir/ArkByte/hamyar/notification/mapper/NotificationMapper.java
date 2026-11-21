package ir.ArkByte.hamyar.notification.mapper;

import java.time.Instant;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.notification.api.dto.FamilyContactRequest;
import ir.ArkByte.hamyar.notification.api.dto.FamilyContactResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationResponse;
import ir.ArkByte.hamyar.notification.api.dto.NotificationSettingsRequest;
import ir.ArkByte.hamyar.notification.api.dto.NotificationSettingsResponse;
import ir.ArkByte.hamyar.notification.api.dto.UpdateFamilyContactRequest;
import ir.ArkByte.hamyar.notification.domain.FamilyContact;
import ir.ArkByte.hamyar.notification.domain.Notification;
import ir.ArkByte.hamyar.notification.domain.NotificationSetting;
import ir.ArkByte.hamyar.user.domain.User;

/**
 * Stateless mappings of family contacts, their notification settings and the in-app feed.
 *
 * <p>Consent is derived from the enable flag: enabling stamps {@code consentGivenAt}, disabling
 * stamps {@code consentRevokedAt} and clears the consent flag (ERD D4). The service supplies
 * {@code now}; the mapper never reads the clock.
 *
 * <p>Requires fetched: {@code familyContact} of the setting when the two are mapped together.
 */
@Component
public class NotificationMapper {

    /** Settings projection embedded in every contact response. */
    public NotificationSettingsResponse toSettingsResponse(NotificationSetting setting) {
        return new NotificationSettingsResponse(
                setting.getChannel(),
                setting.isEnabled(),
                setting.getConsentGivenAt(),
                setting.getConsentRevokedAt(),
                setting.isNotifyReminders(),
                setting.isNotifyAppointments(),
                setting.isIncludeDetails());
    }

    /**
     * Builds a new contact; the owner is a mandatory entity field.
     *
     * <p>The caller normalises the email first ({@code ck_family_contact_email} requires lower
     * case).</p>
     */
    public FamilyContact toNewContact(FamilyContactRequest request, User user) {
        FamilyContact contact = new FamilyContact(user, request.fullName());
        contact.setRelationship(request.relationship());
        contact.setPhone(request.phone());
        contact.setEmail(request.email());
        return contact;
    }

    /**
     * Aligns the consent timestamps with a successful verification (phase 4).
     *
     * <p>The owner's enable flag and the contact's confirmation are both required, so consent is
     * recorded only while the contact is enabled; a verified but disabled contact keeps no live
     * consent.</p>
     */
    public void alignConsentAfterVerification(NotificationSetting setting, Instant now) {
        if (setting == null) {
            return;
        }
        if (setting.isEnabled() && !setting.isConsentGiven()) {
            setting.setConsentGiven(true);
            setting.setConsentGivenAt(now);
            setting.setConsentRevokedAt(null);
        }
    }

    /** Withdraws the consent of a contact that opted out (phase 4). */
    public void revokeConsent(NotificationSetting setting, Instant now) {
        if (setting == null) {
            return;
        }
        setting.setEnabled(false);
        if (setting.isConsentGiven()) {
            setting.setConsentGiven(false);
            setting.setConsentRevokedAt(now);
        }
    }

    /** Builds the settings row of a new contact and records consent when it starts enabled. */
    public NotificationSetting toNewSettings(FamilyContact contact,
                                             NotificationSettingsRequest request, Instant now) {
        NotificationSetting setting = new NotificationSetting(contact, request.channel());
        applySettings(setting, request, now);
        return setting;
    }

    /**
     * Applies settings and moves the consent timestamps. Enabling an already-enabled contact keeps
     * the original {@code consentGivenAt}; disabling revokes consent at {@code now}.
     */
    public void applySettings(NotificationSetting setting, NotificationSettingsRequest request,
                              Instant now) {
        boolean enabled = Boolean.TRUE.equals(request.isEnabled());
        setting.setChannel(request.channel());
        setting.setEnabled(enabled);
        setting.setNotifyReminders(Boolean.TRUE.equals(request.notifyReminders()));
        setting.setNotifyAppointments(Boolean.TRUE.equals(request.notifyAppointments()));
        setting.setIncludeDetails(Boolean.TRUE.equals(request.includeDetails()));

        if (enabled && !setting.isConsentGiven()) {
            setting.setConsentGiven(true);
            setting.setConsentGivenAt(now);
            setting.setConsentRevokedAt(null);
        } else if (!enabled && setting.isConsentGiven()) {
            setting.setConsentGiven(false);
            setting.setConsentRevokedAt(now);
        }
    }

    /** Applies the editable contact fields; null components leave the current value unchanged. */
    public void applyContact(FamilyContact contact, UpdateFamilyContactRequest request) {
        if (request.fullName() != null) {
            contact.setFullName(request.fullName());
        }
        if (request.relationship() != null) {
            contact.setRelationship(request.relationship());
        }
        if (request.phone() != null) {
            contact.setPhone(request.phone());
        }
        if (request.email() != null) {
            contact.setEmail(request.email());
        }
    }

    /** Contact projection with its settings row. */
    public FamilyContactResponse toContactResponse(FamilyContact contact,
                                                   NotificationSetting setting) {
        return new FamilyContactResponse(
                contact.getId(),
                contact.getFullName(),
                contact.getRelationship(),
                contact.getPhone(),
                contact.getEmail(),
                contact.getVerificationStatus(),
                setting == null ? null : toSettingsResponse(setting));
    }

    /** One entry of the in-app feed. */
    public NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getNotificationType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getEntityType(),
                notification.getEntityId(),
                notification.isRead(),
                notification.getCreatedAt());
    }
}

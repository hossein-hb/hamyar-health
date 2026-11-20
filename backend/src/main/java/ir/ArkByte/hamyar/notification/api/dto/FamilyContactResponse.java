package ir.ArkByte.hamyar.notification.api.dto;

import ir.ArkByte.hamyar.notification.domain.FamilyContactVerificationStatus;

/** Family or caregiver contact with its notification settings (API 3.3.5). */
public record FamilyContactResponse(
        Long id,
        String fullName,
        String relationship,
        String phone,
        String email,
        FamilyContactVerificationStatus verificationStatus,
        NotificationSettingsResponse settings) {
}

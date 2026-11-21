package ir.ArkByte.hamyar.notification.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /contacts/{id} (API 3.3.6). Every component is optional and a null value means
 * "leave unchanged". Channel reachability is checked by the service against the merged contact.
 */
public record UpdateFamilyContactRequest(
        @Size(max = 100) String fullName,
        @Size(max = 40) String relationship,
        @Pattern(regexp = "^0\\d{10}$") String phone,
        @Email @Size(max = 254) String email,
        @Valid NotificationSettingsRequest settings) {
}

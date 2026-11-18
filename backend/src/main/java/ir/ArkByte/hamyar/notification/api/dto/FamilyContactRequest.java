package ir.ArkByte.hamyar.notification.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import ir.ArkByte.hamyar.notification.domain.NotificationChannel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /contacts (API 3.3.4). The patient consents by enabling the contact. The API allows
 * a 50 character relationship but {@code family_contacts.relationship} is 40, so the column wins.
 */
public record FamilyContactRequest(
        @NotBlank @Size(max = 100) String fullName,
        @Size(max = 40) String relationship,
        @Pattern(regexp = "^0\\d{10}$") String phone,
        @Email @Size(max = 254) String email,
        @NotNull @Valid NotificationSettingsRequest settings) {

    /** A contact must be reachable and the chosen channel must match an available address. */
    @AssertTrue(message = "a phone or an email is required, and the chosen channel must have its address")
    @JsonIgnore
    public boolean isChannelReachable() {
        if (phone == null && email == null) {
            return false;
        }
        if (settings == null || settings.channel() == null) {
            return true;
        }
        return settings.channel() != NotificationChannel.SMS || phone != null;
    }

    /** EMAIL delivery requires an email address. */
    @AssertTrue(message = "an email address is required for the EMAIL channel")
    @JsonIgnore
    public boolean isEmailPresentForEmailChannel() {
        return settings == null || settings.channel() != NotificationChannel.EMAIL || email != null;
    }
}

package ir.ArkByte.hamyar.notification.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /contacts/verify (phase 4): the single-use code from the email. */
public record ContactVerificationRequest(
        @NotBlank @Size(max = 200) String token) {
}

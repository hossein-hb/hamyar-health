package ir.ArkByte.hamyar.auth.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of the first step of registration and of the password reset: the e-mail address only. */
public record SendOtpRequest(
        @NotBlank @Email @Size(max = 254) String email) {
}

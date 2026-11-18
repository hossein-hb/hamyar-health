package ir.ArkByte.hamyar.appointment.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of PUT /appointments/{id}/session/link (API 3.5.10). */
public record SessionLinkRequest(
        @NotBlank @Size(max = 500) @Pattern(regexp = "^https://.+") String joinUrl) {
}

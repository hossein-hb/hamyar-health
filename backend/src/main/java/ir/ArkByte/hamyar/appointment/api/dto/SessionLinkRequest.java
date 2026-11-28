package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of PUT /appointments/{id}/session/link (API 3.5.10). */
@Schema(description = "Body of `PUT /appointments/{id}/session/link`, set by the doctor.")
public record SessionLinkRequest(
        @Schema(description = "HTTPS URL patients are sent to.", example = "https://meet.example"
                + ".com/hamyar-501", pattern = "^https://.+", maxLength = 500,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 500) @Pattern(regexp = "^https://.+") String joinUrl) {
}

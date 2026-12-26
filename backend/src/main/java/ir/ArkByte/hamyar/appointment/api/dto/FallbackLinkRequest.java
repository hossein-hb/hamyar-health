package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PUT /appointments/{id}/session/fallback-link, submitted by the doctor. */
@Schema(description = "Body of `PUT /appointments/{id}/session/fallback-link`, submitted by the doctor.")
public record FallbackLinkRequest(
        @Schema(description = "Doctor-entered Google Meet URL of the form "
                + "`https://meet.google.com/abc-defg-hij`.", example = "https://meet.google.com/abc-defg-hij",
                maxLength = 500, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 500) String url) {
}

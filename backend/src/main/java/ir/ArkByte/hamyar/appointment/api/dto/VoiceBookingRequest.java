package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /voice-assistant/appointments (API 3.6.1), text variant. The multipart audio
 * variant carries no JSON body, so the service accepts either text or an uploaded file.
 */
@Schema(description = "Body of `POST /voice-assistant/appointments`, text variant. The multipart "
        + "audio variant carries no JSON body.")
public record VoiceBookingRequest(
        @Schema(description = "Free-text booking request.", example = "یک نوبت داخلی برای فردا "
                + "صبح می‌خواهم.", maxLength = 1000,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 1000) String text) {
}

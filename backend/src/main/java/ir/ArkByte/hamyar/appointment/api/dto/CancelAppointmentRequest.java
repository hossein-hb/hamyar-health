package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** Body of PATCH /appointments/{id}/cancel (API 3.5.6). */
@Schema(description = "Body of `PATCH /appointments/{id}/cancel`. The body may be omitted "
        + "entirely.")
public record CancelAppointmentRequest(
        @Schema(description = "Optional reason kept with the cancellation.",
                example = "پیش‌آمد کاری پیش آمد.", maxLength = 255,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 255) String reason) {
}

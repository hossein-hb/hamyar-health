package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Reason recorded by an administrator when granting an emergency doctor-cancellation penalty exemption.")
public record EmergencyExemptionRequest(
        @Schema(description = "Required non-blank reason, up to 255 characters.", example = "Documented emergency", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 255) String reason) {
}

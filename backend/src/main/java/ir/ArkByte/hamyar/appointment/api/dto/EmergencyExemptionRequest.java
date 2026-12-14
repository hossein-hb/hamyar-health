package ir.ArkByte.hamyar.appointment.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmergencyExemptionRequest(
        @NotBlank @Size(max = 255) String reason) {
}

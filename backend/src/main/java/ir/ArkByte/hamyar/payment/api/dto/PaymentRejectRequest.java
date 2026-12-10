package ir.ArkByte.hamyar.payment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Reason for rejecting a pending payment.")
public record PaymentRejectRequest(
        @Schema(description = "Required rejection reason.", example = "Payment could not be confirmed.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 500) String reason) {
}

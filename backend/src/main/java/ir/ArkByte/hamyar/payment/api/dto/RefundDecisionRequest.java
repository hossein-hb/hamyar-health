package ir.ArkByte.hamyar.payment.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Admin approval or rejection decision with a recorded reason. */
public record RefundDecisionRequest(
        @NotBlank @Size(max = 500)
        String reason) {
}

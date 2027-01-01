package ir.ArkByte.hamyar.payment.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Explicit admin confirmation of an offline manual refund and its provider/bank reference. */
public record ManualRefundCompletionRequest(
        @NotBlank @Size(max = 120)
        String reference,
        @Size(max = 500)
        String note) {
}

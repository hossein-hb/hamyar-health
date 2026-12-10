package ir.ArkByte.hamyar.payment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Generic gateway callback acknowledgement; contains no payment details.")
public record PaymentCallbackResponse(boolean accepted, String message) {
}

package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Patient refund request input; the server revalidates ownership and the refundable amount. */
public record RefundRequestCreateRequest(
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 17, fraction = 2)
        BigDecimal amount,
        @NotBlank @Size(max = 500)
        String reason) {
}

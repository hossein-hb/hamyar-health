package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DoctorWithdrawalRequest(
        @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 17, fraction = 2)
        BigDecimal amount,
        @NotBlank @Size(max = 32) String cardNumber,
        @NotBlank @Size(max = 40) String iban) {

    @Override
    public String toString() {
        return "DoctorWithdrawalRequest[amount=" + amount + ", cardNumber=[REDACTED], iban=[REDACTED]]";
    }
}

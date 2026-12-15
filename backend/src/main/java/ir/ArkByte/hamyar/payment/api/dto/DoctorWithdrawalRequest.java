package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Doctor's one-time simulated withdrawal request. Never send patient top-up bank credentials here; raw bank details are validated and masked before persistence.")
public record DoctorWithdrawalRequest(
        @Schema(description = "Positive withdrawal amount in Toman (IRT); at most 17 integer digits and two fractional digits. Must not exceed max(available balance - outstanding debt, 0).", example = "250000.00", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 17, fraction = 2)
        BigDecimal amount,
        @Schema(description = "Full card number for this request only. Structural/Luhn validation requires 16 digits starting with 6 after spaces/hyphens are removed; the submitted field may be at most 32 characters. Ownership is not verified. The value is never returned and only a masked value is stored; no example is shown to avoid publishing banking data.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 32) String cardNumber,
        @Schema(description = "Iranian Sheba (IBAN) for this request only. Structural and MOD-97 checksum validation requires IR followed by 24 digits after spaces/hyphens are removed; the submitted field may be at most 40 characters. Ownership is not verified. The value is never returned and only a masked value is stored; no example is shown to avoid publishing banking data.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 40) String iban) {

    @Override
    public String toString() {
        return "DoctorWithdrawalRequest[amount=" + amount + ", cardNumber=[REDACTED], iban=[REDACTED]]";
    }
}

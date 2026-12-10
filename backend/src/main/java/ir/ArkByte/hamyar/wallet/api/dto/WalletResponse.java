package ir.ArkByte.hamyar.wallet.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Current user's wallet; all monetary amounts are Toman (IRT).")
public record WalletResponse(
        Long id,
        @Schema(description = "Available balance in Toman (IRT), with two decimal places.", example = "50000.00")
        BigDecimal balance,
        String currency,
        Instant createdAt,
        Instant updatedAt) {
}

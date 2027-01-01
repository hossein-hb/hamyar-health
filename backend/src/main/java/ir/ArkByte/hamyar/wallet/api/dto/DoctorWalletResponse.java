package ir.ArkByte.hamyar.wallet.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Authenticated doctor's dedicated wallet. Monetary values are Toman (IRT); no external bank settlement is implied.")
public record DoctorWalletResponse(
        @Schema(description = "Wallet account id.", example = "18") Long id,
        @Schema(description = "Authenticated doctor's id.", example = "42") Long doctorId,
        @Schema(description = "Current available wallet balance in Toman (IRT).", example = "450000.00") BigDecimal balance,
        @Schema(description = "Outstanding doctor debt in Toman (IRT); it is not part of the available balance.", example = "0.00") BigDecimal outstandingDebt,
        @Schema(description = "Currency code.", example = "IRT") String currency,
        @Schema(description = "Accounting execution mode; no external payout occurs.", example = "SIMULATED") String executionMode,
        @Schema(description = "Wallet creation time in ISO-8601 UTC.", example = "2026-12-15T10:00:00Z", format = "date-time") Instant createdAt,
        @Schema(description = "Last balance update time in ISO-8601 UTC.", example = "2026-12-16T10:00:00Z", format = "date-time") Instant updatedAt) {
}

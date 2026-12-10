package ir.ArkByte.hamyar.wallet.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.wallet.domain.WalletTransactionType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Immutable wallet ledger item; monetary amounts are Toman (IRT).")
public record WalletTransactionResponse(
        Long id,
        WalletTransactionType type,
        @Schema(description = "Transaction amount in Toman (IRT).", example = "50000.00")
        BigDecimal amount,
        @Schema(description = "Wallet balance after this entry, in Toman (IRT).", example = "75000.00")
        BigDecimal balanceAfter,
        String referenceType,
        Long referenceId,
        String description,
        Instant createdAt) {
}

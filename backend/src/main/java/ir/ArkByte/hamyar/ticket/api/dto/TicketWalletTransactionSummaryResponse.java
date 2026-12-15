package ir.ArkByte.hamyar.ticket.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.wallet.domain.WalletTransactionType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Summary of the wallet transaction linked to a ticket; amounts are Toman (IRT).")
public record TicketWalletTransactionSummaryResponse(
        Long id,
        WalletTransactionType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String referenceType,
        Long referenceId,
        String description,
        Instant createdAt) {
}

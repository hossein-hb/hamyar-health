package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Immutable simulated financial ledger entry in Toman (IRT).")
public record FinancialLedgerEntryResponse(Long id, String transactionType, BigDecimal amount,
                                           BigDecimal balanceAfter, String referenceType,
                                           Long referenceId, Long appointmentId, Long paymentId,
                                           Instant createdAt, String executionMode) {
}

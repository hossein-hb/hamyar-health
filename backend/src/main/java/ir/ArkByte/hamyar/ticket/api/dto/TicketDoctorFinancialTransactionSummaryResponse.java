package ir.ArkByte.hamyar.ticket.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Summary of the doctor financial transaction linked to a ticket; amounts are Toman (IRT).")
public record TicketDoctorFinancialTransactionSummaryResponse(
        Long id,
        String transactionType,
        BigDecimal amount,
        BigDecimal availableBalanceAfter,
        BigDecimal outstandingDebtAfter,
        String currency,
        String referenceType,
        Long referenceId,
        Long appointmentId,
        Long paymentId,
        Instant createdAt) {
}

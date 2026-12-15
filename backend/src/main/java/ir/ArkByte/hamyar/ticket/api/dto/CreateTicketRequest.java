package ir.ArkByte.hamyar.ticket.api.dto;

import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Body of `POST /api/tickets`: a new support ticket of a patient or a doctor.")
public record CreateTicketRequest(
        @Schema(description = "Ticket category.", example = "WALLET_TRANSACTION")
        TicketCategory category,
        @Schema(description = "Issue type that matches the category and the caller role.",
                example = "FAILED_WITHDRAWAL")
        TicketIssueType issueType,
        @Schema(description = "Short title, trimmed, 1 to 150 characters.", example = "برداشت ناموفق")
        String subject,
        @Schema(description = "Full description, trimmed, 10 to 2000 characters.",
                example = "مبلغ از حساب کم شد ولی برداشت انجام نشد.")
        String description,
        @Schema(description = "Optional wallet transaction of the caller; only for WALLET_TRANSACTION.",
                example = "41")
        Long walletTransactionId,
        @Schema(description = "Appointment of the caller; required only for APPOINTMENT_SESSION.",
                example = "502")
        Long appointmentId) {
}

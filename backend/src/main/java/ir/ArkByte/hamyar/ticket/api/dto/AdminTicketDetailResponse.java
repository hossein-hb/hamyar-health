package ir.ArkByte.hamyar.ticket.api.dto;

import java.time.Instant;
import java.util.List;

import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketPriority;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Full ticket view for an administrator, including requester contact and message thread.")
public record AdminTicketDetailResponse(
        Long id,
        TicketCategory category,
        TicketIssueType issueType,
        String subject,
        String description,
        TicketStatus status,
        TicketPriority priority,
        Instant createdAt,
        Instant updatedAt,
        long messageCount,
        TicketRequesterSummaryResponse requester,
        @Schema(description = "Requester e-mail address.", example = "sara@example.com")
        String requesterEmail,
        @Schema(description = "Requester phone number, if set.", example = "09121234567", nullable = true)
        String requesterPhone,
        @Schema(description = "Administrator handling the ticket, if assigned.", nullable = true)
        TicketAssigneeSummaryResponse assignedTo,
        TicketWalletTransactionSummaryResponse walletTransaction,
        TicketDoctorFinancialTransactionSummaryResponse doctorFinancialTransaction,
        TicketAppointmentSummaryResponse appointment,
        @Schema(description = "Time the ticket was resolved or rejected.", nullable = true)
        Instant resolvedAt,
        List<AdminTicketMessageResponse> messages) {
}

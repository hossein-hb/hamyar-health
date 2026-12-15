package ir.ArkByte.hamyar.ticket.api.dto;

import java.time.Instant;
import java.util.List;

import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Full ticket view of the caller with linked resource summary and all replies.")
public record TicketDetailResponse(
        Long id,
        TicketCategory category,
        TicketIssueType issueType,
        String subject,
        String description,
        TicketStatus status,
        Instant createdAt,
        Instant updatedAt,
        long messageCount,
        TicketWalletTransactionSummaryResponse walletTransaction,
        TicketDoctorFinancialTransactionSummaryResponse doctorFinancialTransaction,
        TicketAppointmentSummaryResponse appointment,
        List<TicketMessageResponse> messages) {
}

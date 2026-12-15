package ir.ArkByte.hamyar.ticket.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketPriority;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One ticket row of the administrator ticket list.")
public record AdminTicketSummaryResponse(
        Long id,
        TicketCategory category,
        TicketIssueType issueType,
        String subject,
        TicketStatus status,
        TicketPriority priority,
        Instant createdAt,
        Instant updatedAt,
        @Schema(description = "Number of messages on the ticket thread.", example = "2")
        long messageCount,
        TicketRequesterSummaryResponse requester,
        @Schema(description = "Administrator handling the ticket, if assigned.", nullable = true)
        TicketAssigneeSummaryResponse assignedTo) {
}

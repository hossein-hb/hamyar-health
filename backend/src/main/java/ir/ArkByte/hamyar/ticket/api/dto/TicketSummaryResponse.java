package ir.ArkByte.hamyar.ticket.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One ticket in the caller's \"my tickets\" list.")
public record TicketSummaryResponse(
        Long id,
        TicketCategory category,
        TicketIssueType issueType,
        String subject,
        TicketStatus status,
        Instant createdAt,
        Instant updatedAt,
        @Schema(description = "Number of messages on the ticket thread.", example = "0")
        long messageCount) {
}

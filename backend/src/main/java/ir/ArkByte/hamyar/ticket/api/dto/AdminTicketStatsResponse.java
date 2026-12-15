package ir.ArkByte.hamyar.ticket.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Ticket counts by status and number of tickets without an assignee.")
public record AdminTicketStatsResponse(
        long total,
        long open,
        long inReview,
        long resolved,
        long rejected,
        @Schema(description = "Tickets with no assigned administrator.")
        long unassigned) {
}

package ir.ArkByte.hamyar.ticket.api.dto;

import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One selectable issue type with its Persian label.")
public record TicketIssueOptionResponse(
        TicketIssueType issueType,
        @Schema(description = "Persian label for the user.", example = "برداشت ناموفق")
        String label) {
}

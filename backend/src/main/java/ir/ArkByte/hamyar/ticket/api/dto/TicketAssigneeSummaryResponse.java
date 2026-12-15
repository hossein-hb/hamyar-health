package ir.ArkByte.hamyar.ticket.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Summary of the administrator currently handling a ticket.")
public record TicketAssigneeSummaryResponse(
        Long id,
        @Schema(description = "Display name of the administrator.", example = "علی رضایی")
        String displayName) {
}

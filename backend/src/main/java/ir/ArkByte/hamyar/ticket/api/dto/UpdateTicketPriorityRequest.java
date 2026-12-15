package ir.ArkByte.hamyar.ticket.api.dto;

import ir.ArkByte.hamyar.ticket.domain.TicketPriority;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Body of `PATCH /admin/tickets/{id}/priority`: new priority, or null to clear it.")
public record UpdateTicketPriorityRequest(
        @Schema(description = "New priority; null removes the priority.", example = "HIGH", nullable = true)
        TicketPriority priority) {
}

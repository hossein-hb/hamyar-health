package ir.ArkByte.hamyar.ticket.api.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Ticket categories and issue types allowed for the caller role.")
public record TicketMetaResponse(
        List<TicketCategoryMetaResponse> categories) {
}

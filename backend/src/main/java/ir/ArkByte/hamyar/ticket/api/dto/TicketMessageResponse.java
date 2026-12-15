package ir.ArkByte.hamyar.ticket.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.ticket.domain.TicketSenderType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One message on a ticket thread. Admin identity is never exposed.")
public record TicketMessageResponse(
        Long id,
        String message,
        Instant createdAt,
        @Schema(description = "Message author side: USER or SUPPORT.", example = "SUPPORT")
        TicketSenderType senderType,
        @Schema(description = "Display label of the author.", example = "پشتیبان همیار")
        String senderLabel) {
}

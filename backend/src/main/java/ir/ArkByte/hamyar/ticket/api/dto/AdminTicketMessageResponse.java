package ir.ArkByte.hamyar.ticket.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.ticket.domain.TicketSenderType;
import ir.ArkByte.hamyar.user.domain.RoleName;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One ticket message as seen by an administrator, including sender identity.")
public record AdminTicketMessageResponse(
        Long id,
        String message,
        Instant createdAt,
        @Schema(description = "Message author side: USER or SUPPORT.", example = "SUPPORT")
        TicketSenderType senderType,
        Long senderId,
        @Schema(description = "Display name of the sender.", example = "علی رضایی")
        String senderName,
        @Schema(description = "Role of the sender.", example = "ADMIN")
        RoleName senderRole) {
}

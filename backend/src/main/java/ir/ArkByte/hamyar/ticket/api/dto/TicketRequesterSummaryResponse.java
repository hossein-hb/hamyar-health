package ir.ArkByte.hamyar.ticket.api.dto;

import ir.ArkByte.hamyar.user.domain.RoleName;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Summary of the patient or doctor who opened a ticket.")
public record TicketRequesterSummaryResponse(
        Long id,
        @Schema(description = "Display name of the requester.", example = "سارا محمدی")
        String displayName,
        @Schema(description = "Requester role: PATIENT or DOCTOR.", example = "PATIENT")
        RoleName role) {
}

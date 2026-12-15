package ir.ArkByte.hamyar.ticket.api.dto;

import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Body of `PATCH /admin/tickets/{id}/status`: the next status and an optional note.")
public record UpdateTicketStatusRequest(
        @NotNull
        @Schema(description = "Target status. Allowed transitions: OPEN to IN_REVIEW or REJECTED, "
                + "IN_REVIEW to RESOLVED or REJECTED.", example = "IN_REVIEW")
        TicketStatus status,
        @Size(max = 2000)
        @Schema(description = "Optional for IN_REVIEW; required for RESOLVED and REJECTED. "
                + "Trimmed, up to 2000 characters; stored as an administrator message.",
                example = "تیکت در حال بررسی است.", nullable = true)
        String note) {

    public UpdateTicketStatusRequest {
        note = note == null ? null : note.trim();
    }
}

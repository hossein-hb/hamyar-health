package ir.ArkByte.hamyar.ticket.api.dto;

import java.util.List;

import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One ticket category with the issue types the caller role may pick.")
public record TicketCategoryMetaResponse(
        TicketCategory category,
        @Schema(description = "Persian label for the user.", example = "تراکنش کیف پول")
        String label,
        List<TicketIssueOptionResponse> issueTypes) {
}

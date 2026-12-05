package ir.ArkByte.hamyar.doctor.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Result of the recurring weekly slot generator (API 3.4.10). */
@Schema(description = "Result of the recurring weekly slot generator.")
public record BulkCreateSlotsResponse(
        @Schema(description = "Number of slots created.", example = "24",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int createdCount,
        @Schema(description = "Number of windows skipped because they overlap an existing slot.",
                example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
        int skippedConflicts) {
}

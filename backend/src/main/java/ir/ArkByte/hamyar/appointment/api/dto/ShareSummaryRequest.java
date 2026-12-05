package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Body of PUT /appointments/{id}/share-summary (API 3.5.8). A null assessmentId clears the
 * assessment link; the service checks that a supplied assessment belongs to the caller.
 */
@Schema(description = "Body of `PUT /appointments/{id}/share-summary`.")
public record ShareSummaryRequest(
        @Schema(description = "Assessment to share; `null` clears the current link.", example = "900",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long assessmentId,
        @Schema(description = "Whether the summary stays shared with the doctor.", example = "true",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Boolean shareSummaryWithDoctor) {
}

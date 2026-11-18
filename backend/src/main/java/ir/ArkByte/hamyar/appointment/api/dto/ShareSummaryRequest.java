package ir.ArkByte.hamyar.appointment.api.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Body of PUT /appointments/{id}/share-summary (API 3.5.8). A null assessmentId clears the
 * assessment link; the service checks that a supplied assessment belongs to the caller.
 */
public record ShareSummaryRequest(
        Long assessmentId,
        @NotNull Boolean shareSummaryWithDoctor) {
}

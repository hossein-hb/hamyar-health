package ir.ArkByte.hamyar.common.exception;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** Standard error body sent by the API (API v2 Appendix B). */
@Schema(description = "Standard error body sent by every failing endpoint.")
public record ErrorResponse(
        @Schema(description = "Moment the error occurred (ISO-8601, UTC).",
                example = "2026-11-28T12:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant timestamp,
        @Schema(description = "HTTP status code, repeated in the body.", example = "422",
                requiredMode = Schema.RequiredMode.REQUIRED)
        int status,
        @Schema(description = "Stable error code of Appendix B, for example `VAL-010`, `AUTH-002`, "
                + "`RES-001`, `BIZ-002` or `SRV-001`.", example = "VAL-010",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String code,
        @Schema(description = "Human-readable summary of the failure.",
                example = "Request validation failed.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String message,
        @Schema(description = "Per-field validation errors; an empty array when the failure is not "
                + "a field validation.", requiredMode = Schema.RequiredMode.REQUIRED,
                example = "[]")
        List<FieldErrorResponse> fieldErrors) {
}

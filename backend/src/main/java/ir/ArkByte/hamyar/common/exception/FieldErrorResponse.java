package ir.ArkByte.hamyar.common.exception;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Per-field validation error. The rejected value is deliberately absent: it could echo a password
 * or a national ID into logs and responses (ERD D15).
 */
@Schema(description = "Per-field validation error. The rejected value is deliberately absent.")
public record FieldErrorResponse(
        @Schema(description = "Request field or query parameter that failed validation.",
                example = "email", requiredMode = Schema.RequiredMode.REQUIRED)
        String field,
        @Schema(description = "Human-readable validation message.",
                example = "must be a well-formed email address",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String message) {
}

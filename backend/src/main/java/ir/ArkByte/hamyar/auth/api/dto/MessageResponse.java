package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Result of an operation that only reports its outcome, e.g. a completed doctor registration. */
@Schema(description = "Result of an operation that only reports its outcome.")
public record MessageResponse(
        @Schema(description = "User-facing status message (Persian).",
                example = "رمز عبور با موفقیت تغییر کرد", requiredMode = Schema.RequiredMode.REQUIRED)
        String message) {
}

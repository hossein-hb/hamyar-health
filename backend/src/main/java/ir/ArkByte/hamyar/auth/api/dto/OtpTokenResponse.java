package ir.ArkByte.hamyar.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Result of the first and the second step of registration and of the password reset: the
 * short-lived token the next step must present, plus a human-readable status.
 */
@Schema(description = "Result of the first and the second step of registration and of the password "
        + "reset: the short-lived token the next step must present, plus a status message. The "
        + "e-mailed code is never part of this body.")
public record OtpTokenResponse(
        @Schema(description = "Token of the next step; present it as `requestToken` (step 2) or "
                + "`signupToken`/`token` (step 3).", example = "8f14e45fceea167a",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String token,
        @Schema(description = "User-facing status message (Persian).",
                example = "کد تایید به ایمیل شما ارسال شد", requiredMode = Schema.RequiredMode.REQUIRED)
        String message) {
}

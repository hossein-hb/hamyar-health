package ir.ArkByte.hamyar.user.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** Compact account projection returned after login and registration (API 2.1.1, 2.1.2). */
@Schema(description = "Compact account projection returned after login and registration.")
public record UserSummaryResponse(
        @Schema(description = "Account id.", example = "42", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Role of the account: `PATIENT`, `DOCTOR` or `ADMIN`.", example = "PATIENT",
                requiredMode = Schema.RequiredMode.REQUIRED)
        RoleName role,
        @Schema(description = "Full name.", example = "علی رضایی", requiredMode = Schema.RequiredMode.REQUIRED)
        String fullName,
        @Schema(description = "E-mail address of the account.", example = "ali@example.com",
                format = "email", requiredMode = Schema.RequiredMode.REQUIRED)
        String email) {
}

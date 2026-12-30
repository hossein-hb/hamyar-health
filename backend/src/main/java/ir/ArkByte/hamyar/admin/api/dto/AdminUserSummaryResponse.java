package ir.ArkByte.hamyar.admin.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** Account row of the administrator user search. */
@Schema(description = "Account summary returned by the administrator user list.")
public record AdminUserSummaryResponse(
        @Schema(description = "Account id.", example = "42") Long id,
        @Schema(description = "Role of the account.", example = "PATIENT") RoleName role,
        @Schema(description = "Full name.", example = "علی رضایی") String fullName,
        @Schema(description = "E-mail address.", example = "ali@example.com") String email,
        @Schema(description = "Phone number.", example = "09120000000") String phone,
        @Schema(description = "Whether the account can sign in.", example = "true") boolean isActive,
        @Schema(description = "Registration time.") Instant createdAt,
        @Schema(description = "Last successful login time.") Instant lastLoginAt) {
}

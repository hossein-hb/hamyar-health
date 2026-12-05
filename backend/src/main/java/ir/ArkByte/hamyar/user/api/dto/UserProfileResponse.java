package ir.ArkByte.hamyar.user.api.dto;

import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** Current profile of the logged-in user (API 2.1.5). The national ID is never returned (ERD D15). */
@Schema(description = "Current profile of the signed-in user. The national id is never part of it.")
public record UserProfileResponse(
        @Schema(description = "Account id.", example = "42", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Role of the account.", example = "PATIENT",
                requiredMode = Schema.RequiredMode.REQUIRED)
        RoleName role,
        @Schema(description = "E-mail address (immutable).", example = "ali@example.com",
                format = "email", requiredMode = Schema.RequiredMode.REQUIRED)
        String email,
        @Schema(description = "Full name.", example = "علی رضایی", requiredMode = Schema.RequiredMode.REQUIRED)
        String fullName,
        @Schema(description = "Mobile number, or null when none was provided.",
                example = "09121234567", pattern = "^0\\d{10}$",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String phone,
        @Schema(description = "Birth date, or null when none was provided.", example = "1955-03-12",
                format = "date", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        LocalDate birthDate,
        @Schema(description = "Instant the account was created.", example = "2026-11-06T09:12:00Z",
                format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {
}

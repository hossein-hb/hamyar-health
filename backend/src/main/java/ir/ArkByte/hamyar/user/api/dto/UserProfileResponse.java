package ir.ArkByte.hamyar.user.api.dto;

import java.time.Instant;
import java.time.LocalDate;

import ir.ArkByte.hamyar.user.domain.RoleName;

/** Current profile of the logged-in user (API 2.1.5). The national ID is never returned (ERD D15). */
public record UserProfileResponse(
        Long id,
        RoleName role,
        String email,
        String fullName,
        String phone,
        LocalDate birthDate,
        Instant createdAt) {
}

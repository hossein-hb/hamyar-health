package ir.ArkByte.hamyar.user.api.dto;

import ir.ArkByte.hamyar.user.domain.RoleName;

/** Compact account projection returned after login and registration (API 2.1.1, 2.1.2). */
public record UserSummaryResponse(
        Long id,
        RoleName role,
        String fullName,
        String email) {
}

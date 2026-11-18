package ir.ArkByte.hamyar.admin.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotNull;

/**
 * Body of PATCH /admin/users/{id}/status (API 3.7.4). {@code isActive} is the documented JSON
 * name of this admin-only control.
 */
public record AdminUpdateUserStatusRequest(
        @NotNull @JsonProperty("isActive") Boolean isActive) {
}

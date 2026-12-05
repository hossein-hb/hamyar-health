package ir.ArkByte.hamyar.admin.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotNull;

/**
 * Body of PATCH /admin/users/{id}/status (API 3.7.4). {@code isActive} is the documented JSON
 * name of this admin-only control.
 */
@Schema(description = "Body of `PATCH /admin/users/{id}/status`.")
public record AdminUpdateUserStatusRequest(
        @Schema(description = "`true` re-enables the account, `false` disables it. A disabled "
                + "account cannot authenticate.", example = "false",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @JsonProperty("isActive") Boolean isActive) {
}

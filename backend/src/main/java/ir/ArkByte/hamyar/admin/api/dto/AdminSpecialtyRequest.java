package ir.ArkByte.hamyar.admin.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /admin/specialties and PUT /admin/specialties/{id} (API 3.7.5, 3.7.6). The API
 * allows 100 characters but {@code specialties.name} is 80, so the column wins.
 */
public record AdminSpecialtyRequest(
        @NotBlank @Size(max = 80) String name) {
}

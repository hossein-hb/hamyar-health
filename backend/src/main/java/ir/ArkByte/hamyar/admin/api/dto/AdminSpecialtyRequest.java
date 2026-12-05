package ir.ArkByte.hamyar.admin.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /admin/specialties and PUT /admin/specialties/{id} (API 3.7.5, 3.7.6). The API
 * allows 100 characters but {@code specialties.name} is 80, so the column wins.
 */
@Schema(description = "Body of `POST /admin/specialties` and `PUT /admin/specialties/{id}`.")
public record AdminSpecialtyRequest(
        @Schema(description = "Specialty name, unique across the catalogue.", example = "داخلی",
                minLength = 1, maxLength = 80, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 80) String name) {
}

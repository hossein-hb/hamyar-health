package ir.ArkByte.hamyar.admin.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PATCH /admin/doctors/{id}/reject (API 3.7.3). */
@Schema(description = "Body of `PATCH /admin/doctors/{id}/reject`.")
public record AdminRejectDoctorRequest(
        @Schema(description = "Reason shown to the doctor.", example = "تصویر مدرک پزشکی خوانا نیست.",
                minLength = 1, maxLength = 500, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 500) String reason) {
}

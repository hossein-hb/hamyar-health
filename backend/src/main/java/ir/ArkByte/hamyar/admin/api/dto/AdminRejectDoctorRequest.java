package ir.ArkByte.hamyar.admin.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PATCH /admin/doctors/{id}/reject (API 3.7.3). */
public record AdminRejectDoctorRequest(
        @NotBlank @Size(max = 500) String reason) {
}

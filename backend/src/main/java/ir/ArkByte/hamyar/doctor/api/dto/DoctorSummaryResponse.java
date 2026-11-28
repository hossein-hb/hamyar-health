package ir.ArkByte.hamyar.doctor.api.dto;

/** Compact doctor projection embedded in appointments, proposals and the schedule. */
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Compact doctor projection embedded in appointments, proposals and the "
        + "schedule.")
public record DoctorSummaryResponse(
        @Schema(description = "Doctor id.", example = "12", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Doctor's full name.", example = "دکتر مریم احمدی",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String name,
        @Schema(description = "The doctor's specialty.", requiredMode = Schema.RequiredMode.REQUIRED)
        SpecialtyResponse specialty) {
}

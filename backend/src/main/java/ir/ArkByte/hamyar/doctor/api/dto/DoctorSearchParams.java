package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Query parameters of GET /doctors (API 3.4.2). Pagination comes from the shared Pageable. */
@Schema(description = "Query parameters of `GET /doctors`. Pagination comes from the shared "
        + "`page`/`size`/`sort` parameters.")
public record DoctorSearchParams(
        @Schema(description = "Case-insensitive part of the doctor's name.", example = "مریم",
                maxLength = 100, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 100) String name,
        @Schema(description = "Only doctors of this specialty.", example = "4",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Positive Integer specialtyId,
        @Schema(description = "Only doctors with an open future slot of this mode; a `BOTH` slot "
                + "matches both.", example = "VIRTUAL", allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        ConsultationType sessionType,
        @Schema(description = "Only doctors with an open slot on this local day.",
                example = "2026-11-09", format = "date",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        LocalDate date,
        @Schema(description = "Only doctors whose structured address is in this province.",
                example = "1", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Positive Long provinceId,
        @Schema(description = "Only doctors whose structured address is in this city.",
                example = "12", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Positive Long cityId,
        @Schema(description = "Only doctors whose structured address is in this district.",
                example = "ونک", maxLength = 80, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 80) String district) {
}

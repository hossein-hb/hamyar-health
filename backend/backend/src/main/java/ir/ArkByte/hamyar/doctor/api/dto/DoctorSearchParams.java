package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.LocalDate;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Query parameters of GET /doctors (API 3.4.2). Pagination comes from the shared Pageable. */
public record DoctorSearchParams(
        @Size(max = 100) String name,
        @Positive Integer specialtyId,
        ConsultationType sessionType,
        LocalDate date,
        @Positive Long provinceId,
        @Positive Long cityId,
        @Size(max = 80) String district) {
}

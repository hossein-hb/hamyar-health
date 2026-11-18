package ir.ArkByte.hamyar.doctor.api.dto;

/** Compact doctor projection embedded in appointments, proposals and the schedule. */
public record DoctorSummaryResponse(
        Long id,
        String name,
        SpecialtyResponse specialty) {
}

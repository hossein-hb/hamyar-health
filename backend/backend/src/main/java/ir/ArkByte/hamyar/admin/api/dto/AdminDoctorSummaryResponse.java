package ir.ArkByte.hamyar.admin.api.dto;

import java.time.Instant;

import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;

/** Doctor row of the admin verification queue (API 3.7.1). */
public record AdminDoctorSummaryResponse(
        Long id,
        String name,
        String email,
        String licenseNumber,
        DoctorVerificationStatus verificationStatus,
        SpecialtyResponse specialty,
        String bio,
        String clinicAddress,
        Instant verifiedAt,
        String rejectionReason,
        Instant createdAt) {
}

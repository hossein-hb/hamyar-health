package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;

/** Profile of the logged-in doctor: public fields plus verification and contact data (API 3.4.7). */
public record DoctorOwnProfileResponse(
        Long id,
        String name,
        SpecialtyResponse specialty,
        String bio,
        String clinicAddress,
        BigDecimal ratingAverage,
        Long ratingCount,
        @JsonProperty("isAcceptingBookings") boolean isAcceptingBookings,
        BigDecimal distanceKm,
        String email,
        String licenseNumber,
        DoctorVerificationStatus verificationStatus,
        Instant verifiedAt,
        String rejectionReason,
        BigDecimal latitude,
        BigDecimal longitude,
        AddressResponse address) {
}

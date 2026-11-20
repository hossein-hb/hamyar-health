package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Public profile of a VERIFIED doctor (API 3.4.3). */
public record DoctorProfileResponse(
        Long id,
        String name,
        SpecialtyResponse specialty,
        String bio,
        String clinicAddress,
        BigDecimal ratingAverage,
        Long ratingCount,
        @JsonProperty("isAcceptingBookings") boolean isAcceptingBookings,
        BigDecimal distanceKm,
        AddressResponse address) {
}

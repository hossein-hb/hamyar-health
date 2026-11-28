package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;

/**
 * Structured address of a doctor (phase 3.5), additive next to the legacy {@code clinicAddress}.
 *
 * @param province province name, or null when the address has no city
 * @param city     city name, or null when the legacy address could not be mapped
 */
public record AddressResponse(
        String province,
        String city,
        String district,
        String addressLine,
        String postalCode,
        BigDecimal lat,
        BigDecimal lng) {
}

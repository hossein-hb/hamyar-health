package ir.ArkByte.hamyar.location.service;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.util.Digits;
import ir.ArkByte.hamyar.doctor.api.dto.AddressRequest;
import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.location.domain.City;
import ir.ArkByte.hamyar.location.repository.CityRepository;

/**
 * Turns the structured address body into an {@link Address} row (phase 3.5).
 *
 * <p>{@code cityId} is resolved against the database, so an unknown city is a validation failure
 * (422) rather than a foreign-key error at flush time.</p>
 */
@Service
public class AddressService {

    private final CityRepository cityRepository;

    public AddressService(CityRepository cityRepository) {
        this.cityRepository = cityRepository;
    }

    /**
     * Applies the request to the doctor's address, creating the row on first use.
     *
     * @param doctor  the profile being edited
     * @param request the submitted address, or null to leave the current one untouched
     */
    public void apply(ir.ArkByte.hamyar.doctor.domain.Doctor doctor, AddressRequest request) {
        if (request == null) {
            return;
        }
        City city = requireCity(request.cityId());
        Address address = doctor.getAddress();
        if (address == null) {
            address = new Address(city, trimToNull(request.district()),
                    trimToNull(request.addressLine()), Digits.toAscii(request.postalCode()),
                    request.lat(), request.lng());
            doctor.setAddress(address);
            return;
        }
        address.setCity(city);
        address.setDistrict(trimToNull(request.district()));
        address.setAddressLine(trimToNull(request.addressLine()));
        address.setPostalCode(Digits.toAscii(request.postalCode()));
        address.setLatitude(request.lat());
        address.setLongitude(request.lng());
    }

    /** The coordinates of the structured address take precedence for the nearby search. */
    public void syncCoordinates(ir.ArkByte.hamyar.doctor.domain.Doctor doctor) {
        Address address = doctor.getAddress();
        if (address == null) {
            return;
        }
        BigDecimal latitude = address.getLatitude();
        BigDecimal longitude = address.getLongitude();
        if (latitude != null && longitude != null) {
            doctor.setLatitude(latitude);
            doctor.setLongitude(longitude);
        }
    }

    private City requireCity(Long cityId) {
        return cityRepository.findById(cityId)
                .orElseThrow(() -> new BusinessRuleViolationException("شهر انتخاب‌شده وجود ندارد"));
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}

package ir.ArkByte.hamyar.location.service;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.util.Digits;
import ir.ArkByte.hamyar.doctor.api.dto.AddressRequest;
import ir.ArkByte.hamyar.doctor.api.dto.AddressResponse;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.location.domain.City;
import ir.ArkByte.hamyar.location.repository.AddressRepository;
import ir.ArkByte.hamyar.location.repository.CityRepository;

/**
 * Structured addresses of a doctor: registration upsert (phase 3.5) and the own-address CRUD list
 * (stage 1: Doctor 1-N Address).
 *
 * <p>{@code cityId} is resolved against the database, so an unknown city is a validation failure
 * (422) rather than a foreign-key error at flush time.</p>
 *
 * <p>The doctor's {@code doctors.latitude/longitude} columns stay the search point of the nearby
 * query; they are kept in sync with the primary address's coordinates.</p>
 */
@Service
public class AddressService {

    private final CityRepository cityRepository;
    private final AddressRepository addressRepository;
    private final DoctorRepository doctorRepository;
    private final DoctorMapper doctorMapper;
    private final JdbcTemplate jdbcTemplate;

    public AddressService(CityRepository cityRepository, AddressRepository addressRepository,
                          DoctorRepository doctorRepository, DoctorMapper doctorMapper,
                          JdbcTemplate jdbcTemplate) {
        this.cityRepository = cityRepository;
        this.addressRepository = addressRepository;
        this.doctorRepository = doctorRepository;
        this.doctorMapper = doctorMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Applies the registration address to the doctor: creates the row on first use (linked to the
     * doctor and marked primary, because it is the first address) or updates the legacy linked row.
     *
     * @param doctor  the profile being registered
     * @param request the submitted address, or null to leave the current one untouched
     */
    @Transactional
    public void apply(Doctor doctor, AddressRequest request) {
        if (request == null) {
            return;
        }
        City city = requireCityForCreate(request.cityId());
        Address address = doctor.getAddress();
        if (address == null) {
            address = new Address(city, trimToNull(request.district()),
                    trimToNull(request.addressLine()), normalizePostalCode(request.postalCode()),
                    request.lat(), request.lng());
            address.setLabel(trimToNull(request.label()));
            address.setPhone(trimToNull(request.phone()));
            doctor.setAddress(address);
            boolean first = doctor.getId() == null || addressRepository.countByDoctorId(doctor.getId()) == 0;
            if (first) {
                address.setPrimary(true);
            } else if (Boolean.TRUE.equals(request.isPrimary())) {
                clearPrimary(doctor.getId(), null);
                address.setPrimary(true);
            }
            return;
        }
        address.setDoctor(doctor);
        address.setCity(city);
        address.setLabel(trimToNull(request.label()));
        address.setPhone(trimToNull(request.phone()));
        address.setDistrict(trimToNull(request.district()));
        address.setAddressLine(trimToNull(request.addressLine()));
        address.setPostalCode(normalizePostalCode(request.postalCode()));
        address.setLatitude(request.lat());
        address.setLongitude(request.lng());
        if (Boolean.TRUE.equals(request.isPrimary()) && !address.isPrimary()) {
            clearPrimary(doctor.getId(), address.getId());
            address.setPrimary(true);
        }
    }

    /** The coordinates of the structured address take precedence for the nearby search. */
    public void syncCoordinates(Doctor doctor) {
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

    /** All saved addresses of the signed-in doctor, the primary row first. */
    @Transactional(readOnly = true)
    public List<AddressResponse> list(Long userId) {
        Doctor doctor = ownDoctor(userId);
        return addressRepository.findByDoctorIdOrderByPrimaryDescIdAsc(doctor.getId()).stream()
                .map(doctorMapper::toAddressResponse)
                .toList();
    }

    /** Creates one address for the signed-in doctor; the first address is primary automatically. */
    @Transactional
    public AddressResponse create(Long userId, AddressRequest request) {
        Doctor doctor = ownDoctor(userId);
        if (request.cityId() == null) {
            throw new FieldValidationException("cityId", "شهر انتخاب‌شده لازم است");
        }
        City city = requireCity(request.cityId());
        boolean first = addressRepository.countByDoctorId(doctor.getId()) == 0;
        boolean makePrimary = first || Boolean.TRUE.equals(request.isPrimary());
        if (makePrimary) {
            clearPrimary(doctor.getId(), null);
        }
        Address address = new Address(city, trimToNull(request.district()),
                trimToNull(request.addressLine()), normalizePostalCode(request.postalCode()),
                request.lat(), request.lng());
        address.setDoctor(doctor);
        address.setLabel(trimToNull(request.label()));
        address.setPhone(trimToNull(request.phone()));
        address.setPrimary(makePrimary);
        addressRepository.save(address);
        syncPrimaryCoordinates(doctor);
        return doctorMapper.toAddressResponse(address);
    }

    /**
     * Updates an own address. {@code cityId} stays required in the body; a null component leaves
     * the current value unchanged, like the project's other partial updates.
     */
    @Transactional
    public AddressResponse update(Long userId, Long addressId, AddressRequest request) {
        Doctor doctor = ownDoctor(userId);
        Address address = addressRepository.findByIdAndDoctorId(addressId, doctor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("نشانی یافت نشد"));
        if (request.cityId() == null) {
            throw new FieldValidationException("cityId", "شهر انتخاب‌شده لازم است");
        }
        address.setDoctor(doctor);
        address.setCity(requireCity(request.cityId()));
        if (request.label() != null) {
            address.setLabel(trimToNull(request.label()));
        }
        if (request.phone() != null) {
            address.setPhone(trimToNull(request.phone()));
        }
        if (request.district() != null) {
            address.setDistrict(trimToNull(request.district()));
        }
        if (request.addressLine() != null) {
            address.setAddressLine(trimToNull(request.addressLine()));
        }
        if (request.postalCode() != null) {
            address.setPostalCode(normalizePostalCode(request.postalCode()));
        }
        if (request.lat() != null || request.lng() != null) {
            if (request.lat() == null || request.lng() == null) {
                throw new FieldValidationException("lat", "lat and lng must be provided together");
            }
            address.setLatitude(request.lat());
            address.setLongitude(request.lng());
        }
        if (Boolean.TRUE.equals(request.isPrimary()) && !address.isPrimary()) {
            clearPrimary(doctor.getId(), address.getId());
            address.setPrimary(true);
        } else if (Boolean.FALSE.equals(request.isPrimary())) {
            address.setPrimary(false);
        }
        addressRepository.save(address);
        syncPrimaryCoordinates(doctor);
        return doctorMapper.toAddressResponse(address);
    }

    /**
     * Deletes an own address. An address referenced by a slot is rejected with 409 (BIZ-004); the
     * check is defensive: it stays correct in stage 2 when {@code availability_slots.address_id}
     * exists.
     */
    @Transactional
    public void delete(Long userId, Long addressId) {
        Doctor doctor = ownDoctor(userId);
        Address address = addressRepository.findByIdAndDoctorId(addressId, doctor.getId())
                .orElseThrow(() -> new ResourceNotFoundException("نشانی یافت نشد"));
        if (isReferencedBySlot(addressId)) {
            throw ConflictException.invalidState(
                    "این نشانی به یک بازه زمانی متصل است و قابل حذف نیست");
        }
        if (doctor.getAddress() != null && addressId.equals(doctor.getAddress().getId())) {
            doctor.setAddress(null);
            doctorRepository.save(doctor);
        }
        addressRepository.delete(address);
        addressRepository.flush();
    }

    private Doctor ownDoctor(Long userId) {
        return doctorRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
    }

    /** Unsets the current primary address of the doctor, except the one being kept. */
    private void clearPrimary(Long doctorId, Long keepId) {
        if (doctorId == null) {
            return;
        }
        addressRepository.findByDoctorIdAndPrimaryTrue(doctorId)
                .filter(existing -> keepId == null || !keepId.equals(existing.getId()))
                .ifPresent(existing -> {
                    existing.setPrimary(false);
                    addressRepository.saveAndFlush(existing);
                });
    }

    /** Copies the primary address coordinates into doctors.latitude/longitude for nearby search. */
    private void syncPrimaryCoordinates(Doctor doctor) {
        if (doctor.getId() == null) {
            return;
        }
        Address primary = addressRepository.findByDoctorIdAndPrimaryTrue(doctor.getId()).orElse(null);
        if (primary != null && primary.getLatitude() != null && primary.getLongitude() != null) {
            doctor.setLatitude(primary.getLatitude());
            doctor.setLongitude(primary.getLongitude());
            doctorRepository.save(doctor);
        }
    }

    private boolean isReferencedBySlot(Long addressId) {
        Boolean hasColumn = jdbcTemplate.queryForObject(
                "select exists (select 1 from information_schema.columns "
                        + "where lower(table_name) = 'availability_slots' "
                        + "and lower(column_name) = 'address_id')",
                Boolean.class);
        if (!Boolean.TRUE.equals(hasColumn)) {
            return false;
        }
        Boolean referenced = jdbcTemplate.queryForObject(
                "select exists (select 1 from availability_slots where address_id = ?)",
                Boolean.class, addressId);
        return Boolean.TRUE.equals(referenced);
    }

    private City requireCity(Long cityId) {
        return cityRepository.findById(cityId)
                .orElseThrow(() -> new BusinessRuleViolationException("شهر انتخاب‌شده وجود ندارد"));
    }

    private City requireCityForCreate(Long cityId) {
        if (cityId == null) {
            throw new FieldValidationException("cityId", "شهر انتخاب‌شده لازم است");
        }
        return requireCity(cityId);
    }

    private static String normalizePostalCode(String postalCode) {
        String trimmed = trimToNull(postalCode);
        return trimmed == null ? null : Digits.toAscii(trimmed);
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}

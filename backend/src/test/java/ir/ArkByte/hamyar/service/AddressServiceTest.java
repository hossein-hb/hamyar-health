package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.api.dto.AddressRequest;
import ir.ArkByte.hamyar.doctor.api.dto.AddressResponse;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.location.domain.City;
import ir.ArkByte.hamyar.location.domain.Province;
import ir.ArkByte.hamyar.location.repository.AddressRepository;
import ir.ArkByte.hamyar.location.repository.CityRepository;
import ir.ArkByte.hamyar.location.service.AddressService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

@ExtendWith(MockitoExtension.class)
class AddressServiceTest {

    private static final long USER_ID = 1L;
    private static final long DOCTOR_ID = 12L;
    private static final long CITY_ID = 280L;

    @Mock private CityRepository cityRepository;
    @Mock private AddressRepository addressRepository;
    @Mock private DoctorRepository doctorRepository;
    @Mock private JdbcTemplate jdbcTemplate;

    private AddressService addressService;
    private Doctor doctor;
    private City city;

    @BeforeEach
    void setUp() {
        addressService = new AddressService(cityRepository, addressRepository, doctorRepository,
                new DoctorMapper(), jdbcTemplate);
        User user = TestFixtures.user(USER_ID, RoleName.DOCTOR);
        doctor = new Doctor(user, TestFixtures.specialty(3, "Cardiology"), "LIC-12345");
        TestFixtures.setField(doctor, "id", DOCTOR_ID);
        Province province = new Province("تهران", "28");
        TestFixtures.setField(province, "id", 28L);
        city = new City(province, "تهران");
        TestFixtures.setField(city, "id", CITY_ID);
    }

    private AddressRequest request(Long cityId, Boolean isPrimary) {
        return new AddressRequest("مطب اصلی", "02188888888", cityId, "ونک",
                "خیابان ولیعصر، پلاک ۱۰", "۱۲۳۴۵۶۷۸۹۰",
                new BigDecimal("35.700000"), new BigDecimal("51.400000"), isPrimary);
    }

    private Address ownAddress(long id, boolean primary) {
        Address address = new Address(city, "ونک", "خیابان ولیعصر", "1234567890",
                new BigDecimal("35.700000"), new BigDecimal("51.400000"));
        TestFixtures.setField(address, "id", id);
        address.setDoctor(doctor);
        address.setPrimary(primary);
        return address;
    }

    @Test
    @DisplayName("creating an address without cityId is rejected with VAL-010")
    void createRequiresCityId() {
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));

        FieldValidationException error = assertThrows(FieldValidationException.class,
                () -> addressService.create(USER_ID, request(null, null)));

        assertEquals("cityId", error.getFieldErrors().getFirst().field());
        verify(cityRepository, never()).findById(anyLong());
    }

    @Test
    @DisplayName("the first address of a doctor is primary, linked to the doctor and syncs nearby coords")
    void createFirstAddressIsPrimaryAndLinksDoctor() {
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(cityRepository.findById(CITY_ID)).thenReturn(Optional.of(city));
        when(addressRepository.countByDoctorId(DOCTOR_ID)).thenReturn(0L);
        when(addressRepository.save(any(Address.class))).thenAnswer(call -> {
            savedAddress = call.getArgument(0);
            return savedAddress;
        });
        when(addressRepository.findByDoctorIdAndPrimaryTrue(DOCTOR_ID))
                .thenAnswer(call -> Optional.ofNullable(savedAddress));

        AddressResponse response = addressService.create(USER_ID, request(CITY_ID, null));

        assertSame(doctor, savedAddress.getDoctor());
        assertTrue(savedAddress.isPrimary());
        assertEquals("مطب اصلی", savedAddress.getLabel());
        assertEquals("02188888888", savedAddress.getPhone());
        assertEquals("1234567890", savedAddress.getPostalCode());
        assertEquals("ونک", savedAddress.getDistrict());
        assertNotNull(response);
        assertEquals(Boolean.TRUE, response.isPrimary());
        assertEquals(CITY_ID, response.cityId());
        assertEquals("تهران", response.province());
        assertEquals("تهران", response.city());
        assertEquals(0, new BigDecimal("35.700000").compareTo(doctor.getLatitude()));
        verify(doctorRepository).save(doctor);
    }

    private Address savedAddress;

    @Test
    @DisplayName("a new primary address unsets the previous primary of the same doctor")
    void createSecondPrimaryUnsetsPrevious() {
        Address previous = ownAddress(5L, true);
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(cityRepository.findById(CITY_ID)).thenReturn(Optional.of(city));
        when(addressRepository.countByDoctorId(DOCTOR_ID)).thenReturn(1L);
        when(addressRepository.findByDoctorIdAndPrimaryTrue(DOCTOR_ID))
                .thenReturn(Optional.of(previous))
                .thenReturn(Optional.empty());
        when(addressRepository.save(any(Address.class))).thenAnswer(call -> call.getArgument(0));

        addressService.create(USER_ID, request(CITY_ID, true));

        assertFalse(previous.isPrimary());
        verify(addressRepository).saveAndFlush(previous);
        ArgumentCaptor<Address> saved = ArgumentCaptor.forClass(Address.class);
        verify(addressRepository).save(saved.capture());
        assertTrue(saved.getValue().isPrimary());
    }

    @Test
    @DisplayName("a second address without isPrimary stays non-primary")
    void createSecondWithoutFlagStaysNonPrimary() {
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(cityRepository.findById(CITY_ID)).thenReturn(Optional.of(city));
        when(addressRepository.countByDoctorId(DOCTOR_ID)).thenReturn(1L);
        when(addressRepository.save(any(Address.class))).thenAnswer(call -> call.getArgument(0));
        ArgumentCaptor<Address> saved = ArgumentCaptor.forClass(Address.class);

        addressService.create(USER_ID, request(CITY_ID, false));

        verify(addressRepository).save(saved.capture());
        assertFalse(saved.getValue().isPrimary());
        verify(addressRepository, never()).saveAndFlush(any(Address.class));
    }

    @Test
    @DisplayName("list returns the doctor's own addresses with the extended fields")
    void listOwnAddresses() {
        Address primary = ownAddress(5L, true);
        primary.setLabel("مطب اصلی");
        primary.setPhone("02188888888");
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(addressRepository.findByDoctorIdOrderByPrimaryDescIdAsc(DOCTOR_ID))
                .thenReturn(List.of(primary));

        List<AddressResponse> result = addressService.list(USER_ID);

        assertEquals(1, result.size());
        assertEquals(5L, result.getFirst().id());
        assertEquals("مطب اصلی", result.getFirst().label());
        assertEquals("02188888888", result.getFirst().phone());
        assertTrue(result.getFirst().isPrimary());
        assertEquals(CITY_ID, result.getFirst().cityId());
        assertEquals("تهران", result.getFirst().province());
    }

    @Test
    @DisplayName("update is partial: null components keep the stored value")
    void updateOwnAddressIsPartial() {
        Address address = ownAddress(5L, false);
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(addressRepository.findByIdAndDoctorId(5L, DOCTOR_ID)).thenReturn(Optional.of(address));
        when(cityRepository.findById(CITY_ID)).thenReturn(Optional.of(city));
        when(addressRepository.save(any(Address.class))).thenAnswer(call -> call.getArgument(0));
        AddressRequest patch = new AddressRequest("شعبه دوم", null, CITY_ID, null, null,
                null, null, null, null);

        AddressResponse response = addressService.update(USER_ID, 5L, patch);

        assertEquals("شعبه دوم", address.getLabel());
        assertEquals("خیابان ولیعصر", address.getAddressLine());
        assertEquals("ونک", address.getDistrict());
        assertEquals("1234567890", address.getPostalCode());
        assertNotNull(response.label());
        verify(addressRepository).save(address);
    }

    @Test
    @DisplayName("update rejects a lone coordinate")
    void updateRequiresCoordinatesPair() {
        Address address = ownAddress(5L, false);
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(addressRepository.findByIdAndDoctorId(5L, DOCTOR_ID)).thenReturn(Optional.of(address));
        when(cityRepository.findById(CITY_ID)).thenReturn(Optional.of(city));

        assertThrows(FieldValidationException.class, () -> addressService.update(USER_ID, 5L,
                new AddressRequest(null, null, CITY_ID, null, null, null,
                        new BigDecimal("35.7"), null, null)));
    }

    @Test
    @DisplayName("update of another doctor's address is 404 RES-001")
    void updateAnotherDoctorsAddressIsNotFound() {
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(addressRepository.findByIdAndDoctorId(99L, DOCTOR_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> addressService.update(USER_ID, 99L, request(CITY_ID, null)));
    }

    @Test
    @DisplayName("making an address primary unsets the previous primary")
    void updateToPrimaryUnsetsPrevious() {
        Address previous = ownAddress(4L, true);
        Address target = ownAddress(5L, false);
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(addressRepository.findByIdAndDoctorId(5L, DOCTOR_ID)).thenReturn(Optional.of(target));
        when(cityRepository.findById(CITY_ID)).thenReturn(Optional.of(city));
        when(addressRepository.findByDoctorIdAndPrimaryTrue(DOCTOR_ID))
                .thenReturn(Optional.of(previous));
        when(addressRepository.save(any(Address.class))).thenAnswer(call -> call.getArgument(0));

        addressService.update(USER_ID, 5L, request(CITY_ID, true));

        assertFalse(previous.isPrimary());
        assertTrue(target.isPrimary());
        verify(addressRepository).saveAndFlush(previous);
    }

    @Test
    @DisplayName("delete of another doctor's address is 404 RES-001")
    void deleteAnotherDoctorsAddressIsNotFound() {
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(addressRepository.findByIdAndDoctorId(99L, DOCTOR_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> addressService.delete(USER_ID, 99L));
    }

    @Test
    @DisplayName("delete of an address referenced by a slot is 409 BIZ-004")
    void deleteReferencedAddressIsConflict() {
        Address address = ownAddress(5L, false);
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(addressRepository.findByIdAndDoctorId(5L, DOCTOR_ID)).thenReturn(Optional.of(address));
        when(jdbcTemplate.queryForObject(contains("information_schema"), eq(Boolean.class)))
                .thenReturn(true);
        when(jdbcTemplate.queryForObject(contains("availability_slots where"), eq(Boolean.class),
                eq(5L))).thenReturn(true);

        ConflictException error = assertThrows(ConflictException.class,
                () -> addressService.delete(USER_ID, 5L));

        assertEquals("BIZ-004", error.getCode());
        verify(addressRepository, never()).delete(any(Address.class));
    }

    @Test
    @DisplayName("delete removes an unreferenced address and clears doctors.address_id when linked")
    void deleteOwnAddressSucceeds() {
        Address address = ownAddress(5L, false);
        doctor.setAddress(address);
        when(doctorRepository.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(addressRepository.findByIdAndDoctorId(5L, DOCTOR_ID)).thenReturn(Optional.of(address));
        when(jdbcTemplate.queryForObject(anyString(), eq(Boolean.class))).thenReturn(false);

        addressService.delete(USER_ID, 5L);

        assertNull(doctor.getAddress());
        verify(doctorRepository).save(doctor);
        verify(addressRepository).delete(address);
        verify(addressRepository).flush();
    }

    @Test
    @DisplayName("registration apply creates the first address with doctor_id and is_primary")
    void registrationApplyCreatesAddressWithDoctorAndPrimary() {
        Doctor fresh = new Doctor(TestFixtures.user(USER_ID, RoleName.DOCTOR),
                TestFixtures.specialty(3, "Cardiology"), "LIC-99999");
        when(cityRepository.findById(CITY_ID)).thenReturn(Optional.of(city));

        addressService.apply(fresh, request(CITY_ID, null));

        Address created = fresh.getAddress();
        assertNotNull(created);
        assertSame(fresh, created.getDoctor());
        assertTrue(created.isPrimary());
        assertEquals("مطب اصلی", created.getLabel());
        assertEquals(city, created.getCity());
        verify(addressRepository, never()).save(any(Address.class));
    }

    @Test
    @DisplayName("registration apply keeps the one-to-one link and repairs the owning doctor link")
    void registrationApplyUpdatesExistingAddress() {
        Address existing = new Address(city, null, "old line", null, null, null);
        TestFixtures.setField(existing, "id", 7L);
        doctor.setAddress(existing);
        existing.setDoctor(null);
        when(cityRepository.findById(CITY_ID)).thenReturn(Optional.of(city));

        addressService.apply(doctor, request(CITY_ID, null));

        assertSame(existing, doctor.getAddress());
        assertSame(doctor, existing.getDoctor());
        assertEquals("خیابان ولیعصر، پلاک ۱۰", existing.getAddressLine());
        assertEquals("1234567890", existing.getPostalCode());
    }
}

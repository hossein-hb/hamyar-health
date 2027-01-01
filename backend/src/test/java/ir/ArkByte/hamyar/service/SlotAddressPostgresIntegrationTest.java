package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.location.repository.AddressRepository;
import ir.ArkByte.hamyar.location.service.AddressService;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import jakarta.persistence.EntityManager;

/**
 * Verifies the V51 link availability_slots.address_id -> addresses(id) ON DELETE RESTRICT against
 * a real PostgreSQL database, and that AddressService.delete rejects a slot-referenced address
 * with 409 BIZ-004.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({AddressService.class, DoctorMapper.class})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class SlotAddressPostgresIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");

    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AddressService addressService;
    @Autowired private AddressRepository addressRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private SpecialtyRepository specialtyRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;

    private Role doctorRole;
    private Specialty specialty;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("HAMYAR_PG_TEST_URL"));
        registry.add("spring.datasource.username",
                () -> envOrDefault("HAMYAR_PG_TEST_USERNAME", "postgres"));
        registry.add("spring.datasource.password",
                () -> envOrDefault("HAMYAR_PG_TEST_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @BeforeEach
    void setUp() {
        doctorRole = roleRepository.findByName(RoleName.DOCTOR).orElseThrow();
        specialty = specialtyRepository.save(
                new Specialty("Slot address integration " + UUID.randomUUID()));
    }

    @Test
    @DisplayName("V51 adds address_id, the FK and the address index without touching location_address")
    void migrationAddsSlotAddressColumnAndIndex() {
        Integer column = jdbcTemplate.queryForObject("""
                select count(*) from information_schema.columns
                 where table_schema = current_schema()
                   and table_name = 'availability_slots'
                   and column_name = 'address_id'
                """, Integer.class);
        assertEquals(1, column);

        Integer index = jdbcTemplate.queryForObject("""
                select count(*) from pg_indexes
                 where schemaname = current_schema()
                   and tablename = 'availability_slots'
                   and indexname = 'ix_availability_slots_address'
                """, Integer.class);
        assertEquals(1, index);

        String deleteAction = jdbcTemplate.queryForObject("""
                select confdeltype::text from pg_constraint
                 where conname = 'fk_availability_slots_address'
                   and connamespace = current_schema()::regnamespace
                """, String.class);
        assertEquals("r", deleteAction);
    }

    @Test
    @DisplayName("AddressService.delete rejects an address linked to a slot with 409 BIZ-004")
    void deletingAddressReferencedBySlotIsConflict() {
        Seeded seeded = seedSlotWithAddress();

        ConflictException error = assertThrows(ConflictException.class,
                () -> addressService.delete(seeded.userId(), seeded.addressId()));

        assertEquals("BIZ-004", error.getCode());
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from addresses where id = ?", Integer.class,
                seeded.addressId()));
    }

    @Test
    @DisplayName("The database FK rejects a direct delete of a slot-referenced address")
    void foreignKeyRestrictsDeletingReferencedAddress() {
        Seeded seeded = seedSlotWithAddress();

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "delete from addresses where id = ?", seeded.addressId()));
    }

    private Seeded seedSlotWithAddress() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        User user = new User("slot-address-" + suffix + "@example.test",
                "$2a$10$slot.address.integration.test.hash",
                "Slot Address Doctor", nationalId(suffix), doctorRole);
        user.setPasswordChangedAt(NOW);
        user = userRepository.save(user);
        Doctor doctor = doctorRepository.save(
                new Doctor(user, specialty, "SLOT-" + suffix.substring(0, 20)));

        Address address = new Address(null, "ونک", "خیابان ولیعصر", null, null, null);
        address.setDoctor(doctor);
        address.setPrimary(true);
        address = addressRepository.save(address);

        AvailabilitySlot slot = new AvailabilitySlot(doctor, NOW.plusSeconds(3600),
                NOW.plusSeconds(5400), SlotSessionType.IN_PERSON);
        slot.setLocationAddress(address.toSingleLine());
        slot.setAddress(address);
        slotRepository.save(slot);
        entityManager.flush();
        return new Seeded(user.getId(), address.getId());
    }

    private record Seeded(Long userId, Long addressId) {
    }

    private static String nationalId(String suffix) {
        long value = Math.floorMod(
                Long.parseUnsignedLong(suffix.substring(0, 15), 16), 9_000_000_000L)
                + 1_000_000_000L;
        return String.format("%010d", value);
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}

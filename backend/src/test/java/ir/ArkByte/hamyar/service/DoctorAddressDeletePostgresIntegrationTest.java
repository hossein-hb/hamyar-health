package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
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
 * Exercises {@link AddressService#delete(Long, Long)} against a real PostgreSQL database and a
 * real Hibernate session, including the legacy doctor-address link ({@code doctors.address_id})
 * whose one-to-one mapping has {@code orphanRemoval = true}. The in-memory H2 suite uses mocks
 * for this path and cannot show whether the removal is scheduled twice.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({AddressService.class, DoctorMapper.class})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class DoctorAddressDeletePostgresIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");

    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AddressService addressService;
    @Autowired private AddressRepository addressRepository;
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
                new Specialty("Address delete integration " + UUID.randomUUID()));
    }

    @Test
    @DisplayName("deleting the linked address removes it, clears doctors.address_id and keeps the other address")
    void deletingLinkedAddressClearsDoctorLink() {
        Doctor doctor = newDoctor();
        Address linked = new Address(null, "Linked district", "Linked line", null, null, null);
        linked.setDoctor(doctor);
        linked.setPrimary(true);
        linked = addressRepository.save(linked);
        doctor.setAddress(linked);
        Address other = new Address(null, "Other district", "Other line", null, null, null);
        other.setDoctor(doctor);
        other = addressRepository.save(other);
        entityManager.flush();
        entityManager.clear();

        Long doctorId = doctor.getId();
        Long linkedId = linked.getId();
        Long otherId = other.getId();
        Long userId = doctor.getUser().getId();
        assertEquals(linkedId, jdbcTemplate.queryForObject(
                "select address_id from doctors where id = ?", Long.class, doctorId));

        addressService.delete(userId, linkedId);
        entityManager.flush();

        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from addresses where id = ?", Integer.class, linkedId));
        assertNull(jdbcTemplate.queryForObject(
                "select address_id from doctors where id = ?", Long.class, doctorId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from addresses where id = ?", Integer.class, otherId));
        assertTrue(addressRepository.findById(otherId).isPresent());
        assertFalse(addressRepository.findById(linkedId).isPresent());
    }

    @Test
    @DisplayName("deleting a non-linked address leaves doctors.address_id unchanged")
    void deletingNonLinkedAddressKeepsDoctorLink() {
        Doctor doctor = newDoctor();
        Address linked = new Address(null, "Linked district", "Linked line", null, null, null);
        linked.setDoctor(doctor);
        linked.setPrimary(true);
        linked = addressRepository.save(linked);
        doctor.setAddress(linked);
        Address other = new Address(null, "Other district", "Other line", null, null, null);
        other.setDoctor(doctor);
        other = addressRepository.save(other);
        entityManager.flush();
        entityManager.clear();

        Long doctorId = doctor.getId();
        Long linkedId = linked.getId();
        Long otherId = other.getId();
        Long userId = doctor.getUser().getId();

        addressService.delete(userId, otherId);
        entityManager.flush();

        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from addresses where id = ?", Integer.class, otherId));
        assertEquals(linkedId, jdbcTemplate.queryForObject(
                "select address_id from doctors where id = ?", Long.class, doctorId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from addresses where id = ?", Integer.class, linkedId));
        assertFalse(addressRepository.findById(otherId).isPresent());
    }

    private Doctor newDoctor() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        User user = new User("address-delete-" + suffix + "@example.test",
                "$2a$10$address.delete.integration.test.hash",
                "Address Delete Doctor", nationalId(suffix), doctorRole);
        user.setPasswordChangedAt(NOW);
        user = userRepository.save(user);
        Doctor doctor = new Doctor(user, specialty, "ADDR-" + suffix.substring(0, 20));
        return doctorRepository.save(doctor);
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

package ir.ArkByte.hamyar.doctor.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.data.domain.PageRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorNearbyParams;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorProfileResponse;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.config.PricingProperties;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.location.service.AddressService;
import jakarta.persistence.EntityManager;

@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DoctorService.class, DoctorMapper.class, NearbyDoctorsPostgresIntegrationTest.TestConfig.class})
@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")
class NearbyDoctorsPostgresIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-04T12:00:00Z");
    private static final AtomicLong ID_SEQUENCE = new AtomicLong(1_000_000_000L);

    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private DoctorService doctorService;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpecialtyRepository specialtyRepository;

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
        specialty = specialtyRepository.save(new Specialty("Nearby Integration " + UUID.randomUUID()));
    }

    @Test
    @DisplayName("PostgreSQL keeps nearest ordering and filters exact-radius, slot and verification cases")
    void haversineWorksAcrossAntimeridianWithPostgresNumericCoordinates() {
        Doctor center = doctor("Center", 0, 179.95, DoctorVerificationStatus.VERIFIED, true);
        Doctor acrossDateline = doctor("Across", 0, -179.99, DoctorVerificationStatus.VERIFIED, true);
        Doctor fartherWithinRadius = doctor("East", 0, 179.80, DoctorVerificationStatus.VERIFIED, true);
        doctor("Outside", 0, -179.50, DoctorVerificationStatus.VERIFIED, true);
        doctor("NoSlot", 0, -179.98, DoctorVerificationStatus.VERIFIED, false);
        doctor("Pending", 0, -179.97, DoctorVerificationStatus.PENDING, true);
        entityManager.flush();
        entityManager.clear();

        List<DoctorProfileResponse> results = doctorService.nearby(new DoctorNearbyParams(
                BigDecimal.ZERO, new BigDecimal("179.950000"), 20), PageRequest.of(0, 20)).content();

        assertEquals(List.of(center.getId(), acrossDateline.getId(), fartherWithinRadius.getId()),
                results.stream().map(DoctorProfileResponse::id).toList());
        assertEquals(BigDecimal.ZERO.setScale(1), results.getFirst().distanceKm());
        assertTrue(results.get(1).distanceKm().compareTo(results.get(2).distanceKm()) < 0);
    }

    @Test
    @DisplayName("a search near a pole checks all longitudes when its spherical cap reaches the pole")
    void polarSearchIncludesOppositeMeridianWithinRadius() {
        Doctor center = doctor("PolarCenter", 89.8, 0, DoctorVerificationStatus.VERIFIED, true);
        Doctor oppositeMeridian = doctor("PolarAcross", 89.85, 179, DoctorVerificationStatus.VERIFIED, true);
        entityManager.flush();
        entityManager.clear();

        List<DoctorProfileResponse> results = doctorService.nearby(new DoctorNearbyParams(
                new BigDecimal("89.800000"), BigDecimal.ZERO, 50), PageRequest.of(0, 20)).content();

        assertEquals(List.of(center.getId(), oppositeMeridian.getId()),
                results.stream().map(DoctorProfileResponse::id).toList());
    }

    @Test
    @DisplayName("nearby returns no more than the configured maximum, nearest first")
    void nearbyAppliesTheResultLimitInPostgres() {
        List<Doctor> inserted = new ArrayList<>();
        for (int index = 0; index < DoctorService.MAX_NEARBY_RESULTS + 5; index++) {
            inserted.add(doctor("Limit" + index, 0, index * 0.0001,
                    DoctorVerificationStatus.VERIFIED, true));
        }
        entityManager.flush();
        entityManager.clear();

        List<DoctorProfileResponse> results = doctorService.nearby(new DoctorNearbyParams(
                BigDecimal.ZERO, BigDecimal.ZERO, 10), PageRequest.of(0, 20)).content();

        assertEquals(DoctorService.MAX_NEARBY_RESULTS, results.size());
        assertEquals(inserted.getFirst().getId(), results.getFirst().id());
        assertTrue(results.getFirst().distanceKm().compareTo(results.getLast().distanceKm()) <= 0);
    }

    @Test
    @DisplayName("Flyway installs the partial GiST index used by nearby coordinate bounds")
    void flywayInstallsNearbyCoordinateIndex() {
        Integer indexes = jdbcTemplate.queryForObject("""
                select count(*) from pg_indexes
                 where schemaname = current_schema()
                   and tablename = 'doctors'
                   and indexname = 'ix_doctors_nearby_coords_gist'
                """, Integer.class);

        assertEquals(1, indexes);
    }

    private Doctor doctor(String label, double latitude, double longitude,
                          DoctorVerificationStatus status, boolean openSlot) {
        long sequence = ID_SEQUENCE.incrementAndGet();
        String nationalId = Long.toString(sequence);
        User user = new User("nearby-" + UUID.randomUUID() + "@example.com",
                "$2a$10$nearby.integration.test.hash", "Nearby " + label, nationalId, doctorRole);
        user.setPasswordChangedAt(NOW);
        userRepository.save(user);

        Doctor doctor = new Doctor(user, specialty, "NEARBY-" + sequence);
        doctor.setVerificationStatus(status);
        if (status == DoctorVerificationStatus.VERIFIED) {
            doctor.setVerifiedAt(NOW.minusSeconds(60));
        }
        doctor.setLatitude(coordinate(latitude));
        doctor.setLongitude(coordinate(longitude));
        doctorRepository.save(doctor);

        if (openSlot) {
            AvailabilitySlot slot = new AvailabilitySlot(doctor, NOW.plusSeconds(3600),
                    NOW.plusSeconds(5400), SlotSessionType.IN_PERSON);
            slot.setLocationAddress("Nearby test clinic");
            slot.setOpen(true);
            entityManager.persist(slot);
        }
        return doctor;
    }

    private static BigDecimal coordinate(double value) {
        return BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP);
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null ? fallback : value;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        Clock nearbyTestClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        ZoneId nearbyTestZone() {
            return ZoneId.of("UTC");
        }

        @Bean
        AddressService nearbyTestAddressService() {
            return mock(AddressService.class);
        }

        @Bean
        PricingProperties nearbyPricingProperties() {
            return new PricingProperties();
        }

        @Bean
        AuditService nearbyAuditService() {
            return mock(AuditService.class);
        }
    }
}
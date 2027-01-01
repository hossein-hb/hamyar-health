package ir.ArkByte.hamyar.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import ir.ArkByte.hamyar.support.AbstractPostgresIntegrationTest;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.BookingProposalRepository;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.common.integration.GeminiClient;
import ir.ArkByte.hamyar.common.security.ActiveUserDirectory;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.repository.CommissionPolicyRepository;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.location.domain.City;
import ir.ArkByte.hamyar.location.repository.CityRepository;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Real PostgreSQL integration of the deterministic assistant flow.
 *
 * <p>Flyway applies every migration, Hibernate validates the real schema, the HTTP stack uses the
 * real security chain and CSRF protection, and the assistant creates and confirms proposals through
 * the existing appointments module. Only the external Gemini client, the token registry and the
 * clock are replaced. The class runs in its own randomly named schema on the disposable
 * PostgreSQL database, so other test classes cannot affect its repository counts. The schema
 * is dropped after the class.</p>
 */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "hamyar.payment.mock.enabled=true",
        "hamyar.reminder.dispatch-initial-delay-ms=3600000",
        "hamyar.reminder.dispatch-interval-ms=3600000"
})
@AutoConfigureMockMvc
@Transactional
class AssistantFallbackPostgresIntegrationTest extends AbstractPostgresIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-16T09:00:00Z");
    private static final ZoneId ZONE = ZoneId.of("Asia/Tehran");
    private static final String CSRF = "integration-csrf-token";
    private static final String TOKEN_PATIENT = "integration-patient-token";
    private static final String TOKEN_PATIENT2 = "integration-patient2-token";
    private static final String TOKEN_DOCTOR = "integration-doctor-token";
    private static final AtomicLong FIXTURE_SEQUENCE = new AtomicLong(1_000_000_000L);
    private static final String SCHEMA =
            "assistant_fallback_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    private static boolean schemaPrepared;

    @Autowired private MockMvc mockMvc;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpecialtyRepository specialtyRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private CityRepository cityRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private BookingProposalRepository proposalRepository;
    @Autowired private CommissionPolicyRepository commissionPolicyRepository;

    @MockitoBean private GeminiClient geminiClient;
    @MockitoBean private JwtAccessTokenIssuer accessTokenIssuer;
    @MockitoBean private AccessTokenStore accessTokenStore;
    @MockitoBean private ActiveUserDirectory activeUserDirectory;
    @MockitoBean private Clock clock;

    private User patient;
    private User patient2;
    private Doctor doctor;
    private AvailabilitySlot slot;
    private Specialty neurology;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        prepareSchema();
        registry.add("spring.datasource.url",
                () -> withCurrentSchema(postgresUrl(), SCHEMA));
        registry.add("spring.datasource.username",
                () -> postgresUsername());
        registry.add("spring.datasource.password",
                () -> postgresPassword());
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.schemas", () -> SCHEMA);
        registry.add("spring.flyway.default-schema", () -> SCHEMA);
        registry.add("spring.flyway.create-schemas", () -> "false");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }

    @AfterAll
    static void dropIsolatedSchema() throws Exception {
        if (!schemaPrepared) {
            return;
        }
        try (Connection connection = DriverManager.getConnection(postgresUrl(),
                postgresUsername(),
                postgresPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        }
        schemaPrepared = false;
    }

    private static synchronized void prepareSchema() {
        if (schemaPrepared) {
            return;
        }
        try (Connection connection = DriverManager.getConnection(postgresUrl(),
                postgresUsername(),
                postgresPassword());
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + SCHEMA);
            schemaPrepared = true;
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to prepare the isolated assistant test schema", exception);
        }
    }

    private static String withCurrentSchema(String url, String schema) {
        return url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema;
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be configured for PostgreSQL tests");
        }
        return value;
    }

    @BeforeEach
    void setUp() {
        lenient().when(clock.instant()).thenReturn(NOW);
        lenient().when(clock.getZone()).thenReturn(ZONE);
        lenient().when(accessTokenStore.isActive(anyString())).thenReturn(true);
        lenient().when(activeUserDirectory.isActive(any())).thenReturn(true);
        lenient().when(activeUserDirectory.isActive((Long) any())).thenReturn(true);
        lenient().when(geminiClient.chatJson(anyString(), any()))
                .thenThrow(new ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException(
                        "Gemini unavailable in integration test"));

        Role patientRole = roleRepository.findByName(RoleName.PATIENT).orElseThrow();
        Role doctorRole = roleRepository.findByName(RoleName.DOCTOR).orElseThrow();
        Role adminRole = roleRepository.findByName(RoleName.ADMIN).orElseThrow();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        User admin = saveUser("admin-" + suffix, "مدیر تست", adminRole);
        commissionPolicyRepository.saveAndFlush(new CommissionPolicy(1L, BigDecimal.ZERO, admin));

        patient = saveUser("patient-" + suffix, "بیمار تست", patientRole);
        patient2 = saveUser("patient2-" + suffix, "بیمار دوم", patientRole);
        User doctorUser = saveUser("doctor-" + suffix, "دکتر مریم رضایی", doctorRole);
        User otherDoctorUser = saveUser("doctor2-" + suffix, "دکتر علی احمدی", doctorRole);
        User cardiologyUser = saveUser("doctor3-" + suffix, "دکتر سارا کریمی", doctorRole);
        User unverifiedUser = saveUser("doctor4-" + suffix, "دکتر نازنین نوری", doctorRole);

        neurology = specialtyRepository.findByNameIgnoreCase("مغز و اعصاب").orElseThrow();
        Specialty cardiology = specialtyRepository.findByNameIgnoreCase("قلب و عروق")
                .orElseThrow();
        City tehran = city("تهران");
        City isfahan = city("اصفهان");
        Instant slotStart = Instant.parse("2026-12-17T06:30:00Z");
        Instant slotEnd = Instant.parse("2026-12-17T07:00:00Z");

        doctor = saveDoctor(doctorUser, neurology, tehran, true, true, "LIC-" + suffix);
        slot = saveSlot(doctor, slotStart, slotEnd);
        Doctor otherCityDoctor = saveDoctor(otherDoctorUser, neurology, isfahan, true, true,
                "LIC2-" + suffix);
        saveSlot(otherCityDoctor, slotStart, slotEnd);
        Doctor wrongSpecialty = saveDoctor(cardiologyUser, cardiology, tehran, true, true,
                "LIC3-" + suffix);
        saveSlot(wrongSpecialty, slotStart, slotEnd);
        Doctor unverified = saveDoctor(unverifiedUser, neurology, tehran, false, true,
                "LIC4-" + suffix);
        saveSlot(unverified, slotStart.minusSeconds(1800), slotStart.minusSeconds(1500));

        stubToken(TOKEN_PATIENT, patient.getId(), RoleName.PATIENT);
        stubToken(TOKEN_PATIENT2, patient2.getId(), RoleName.PATIENT);
        stubToken(TOKEN_DOCTOR, doctorUser.getId(), RoleName.DOCTOR);
    }

    @Test
    @DisplayName("Flyway seeded the Persian specialty names used by the fallback engine")
    void persianSpecialtyNamesMatchDatabaseRows() {
        Set<String> names = specialtyRepository.findAll().stream()
                .map(Specialty::getName).collect(Collectors.toSet());
        assertTrue(names.containsAll(List.of(
                "پزشکی عمومی", "بیماری‌های داخلی", "قلب و عروق", "مغز و اعصاب", "پوست و مو",
                "ارتوپدی", "گوش، حلق و بینی", "گوارش", "روان‌پزشکی", "کودکان")));
        assertEquals("مغز و اعصاب", neurology.getName());
    }

    @Test
    @DisplayName("fallback with all constraints creates one real proposal, confirms once and rejects duplicates")
    void fallbackConversationCreatesAndConfirmsProposal() throws Exception {
        String chatBody = "{\"history\":[{\"role\":\"user\",\"content\":"
                + "\"سردرد دارم، حضوری، ۲۶ آذر ۱۴۰۵، با دکتر رضایی در تهران، ساعت ۱۰ صبح\"}]}";
        MvcResult chat = mockMvc.perform(post("/voice-assistant/chat")
                        .with(asPatient(TOKEN_PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content(chatBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PROPOSAL"))
                .andExpect(jsonPath("$.mode").value("FALLBACK"))
                .andExpect(jsonPath("$.options.length()").value(1))
                .andReturn();
        String body = chat.getResponse().getContentAsString(StandardCharsets.UTF_8);
        long proposalId = ((Number) JsonPath.read(body, "$.proposal.id")).longValue();
        assertEquals(doctor.getId(), ((Number) JsonPath.read(body, "$.proposal.doctor.id")).longValue());
        assertEquals(slot.getId(), ((Number) JsonPath.read(body, "$.proposal.slot.id")).longValue());
        assertEquals("مغز و اعصاب", JsonPath.read(body, "$.proposal.specialty.name"));
        assertEquals("DRAFT", JsonPath.read(body, "$.proposal.status"));
        assertEquals(1, proposalRepository.count());

        // Another patient cannot confirm the proposal.
        mockMvc.perform(post("/voice-assistant/appointments/{id}/confirm", proposalId)
                        .with(asPatient(TOKEN_PATIENT2))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        assertEquals(0, appointmentRepository.count());

        mockMvc.perform(post("/voice-assistant/appointments/{id}/confirm", proposalId)
                        .with(asPatient(TOKEN_PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.doctor.id").value(doctor.getId()));
        assertEquals(1, appointmentRepository.count());
        assertEquals("CONFIRMED", JsonPath.read(
                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .get("/voice-assistant/appointments/{id}", proposalId)
                                .with(asPatient(TOKEN_PATIENT)))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8),
                "$.status"));

        // A second confirm is rejected and never creates a duplicate appointment.
        mockMvc.perform(post("/voice-assistant/appointments/{id}/confirm", proposalId)
                        .with(asPatient(TOKEN_PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertEquals(1, appointmentRepository.count());

        // The booked slot is no longer offered to another patient, and no proposal is fabricated.
        String secondChat = "{\"history\":[{\"role\":\"user\",\"content\":"
                + "\"سردرد دارم، حضوری، ۲۶ آذر ۱۴۰۵، با دکتر رضایی در تهران، ساعت ۱۰ صبح\"}]}";
        mockMvc.perform(post("/voice-assistant/chat")
                        .with(asPatient(TOKEN_PATIENT2))
                        .contentType(MediaType.APPLICATION_JSON).content(secondChat))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("NO_AVAILABILITY"))
                .andExpect(jsonPath("$.proposal").doesNotExist());
        assertEquals(1, proposalRepository.count());
    }

    @Test
    @DisplayName("specialty, city and time constraints exclude other doctors and never create a weak proposal")
    void constraintsExcludeOtherDoctors() throws Exception {
        String chatBody = "{\"history\":[{\"role\":\"user\",\"content\":"
                + "\"سردرد دارم، حضوری، ۲۶ آذر ۱۴۰۵، در تهران، ساعت ۱۰ صبح\"}]}";
        MvcResult result = mockMvc.perform(post("/voice-assistant/chat")
                        .with(asPatient(TOKEN_PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content(chatBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PROPOSAL"))
                .andExpect(jsonPath("$.options.length()").value(1))
                .andExpect(jsonPath("$.options[0].doctorId").value(doctor.getId()))
                .andReturn();
        assertNotNull(result.getResponse().getContentAsString());

        long proposalsBefore = proposalRepository.count();
        String missingDoctor = "{\"history\":[{\"role\":\"user\",\"content\":"
                + "\"سردرد دارم، حضوری، فردا، با دکتر ناموجود، در تهران، ساعت ۱۰ صبح\"}]}";
        mockMvc.perform(post("/voice-assistant/chat")
                        .with(asPatient(TOKEN_PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content(missingDoctor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("NO_AVAILABILITY"))
                .andExpect(jsonPath("$.proposal").doesNotExist());
        assertEquals(proposalsBefore, proposalRepository.count());
    }

    @Test
    @DisplayName("a past Solar Hijri date asks for another date and creates no proposal")
    void pastDateCreatesNoProposal() throws Exception {
        String chatBody = "{\"history\":[{\"role\":\"user\",\"content\":"
                + "\"سردرد دارم، حضوری، ۲۴ آذر ۱۴۰۵\"}]}";
        mockMvc.perform(post("/voice-assistant/chat")
                        .with(asPatient(TOKEN_PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content(chatBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ASK"))
                .andExpect(jsonPath("$.mode").value("FALLBACK"))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("گذشته")));
        assertEquals(0, proposalRepository.count());
    }

    @Test
    @DisplayName("Gemini mode resolves the Persian specialty from the database and confirms through the same flow")
    void geminiModeCreatesAndConfirmsProposal() throws Exception {
        org.mockito.Mockito.doReturn(
                "{\"problem\":\"سردرد\",\"specialty\":\"Neurology\",\"sessionType\":\"IN_PERSON\","
                        + "\"dayFrom\":\"2026-12-17\",\"dayTo\":\"2026-12-17\",\"question\":null}")
                .when(geminiClient).chatJson(anyString(), any());
        String chatBody = "{\"history\":[{\"role\":\"user\",\"content\":"
                + "\"سردرد دارم و حضوری می‌خواهم\"}]}";
        MvcResult chat = mockMvc.perform(post("/voice-assistant/chat")
                        .with(asPatient(TOKEN_PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content(chatBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PROPOSAL"))
                .andExpect(jsonPath("$.mode").value("AI"))
                .andReturn();
        String body = chat.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals("مغز و اعصاب", JsonPath.read(body, "$.proposal.specialty.name"));
        long proposalId = ((Number) JsonPath.read(body, "$.proposal.id")).longValue();

        mockMvc.perform(post("/voice-assistant/appointments/{id}/confirm", proposalId)
                        .with(asPatient(TOKEN_PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated());
        assertEquals(1, appointmentRepository.count());
    }

    @Test
    @DisplayName("authentication, doctor-only denial and CSRF protect the assistant chat endpoint")
    void securityAndCsrfProtectChat() throws Exception {
        String chatBody = "{\"history\":[{\"role\":\"user\",\"content\":\"سردرد دارم\"}]}";

        mockMvc.perform(post("/voice-assistant/chat")
                        .with(csrfOnly())
                        .contentType(MediaType.APPLICATION_JSON).content(chatBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));

        mockMvc.perform(post("/voice-assistant/chat")
                        .with(asPatient(TOKEN_DOCTOR))
                        .contentType(MediaType.APPLICATION_JSON).content(chatBody))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/voice-assistant/chat")
                        .with(bearerOnly(TOKEN_PATIENT))
                        .contentType(MediaType.APPLICATION_JSON).content(chatBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));

        assertEquals(0, proposalRepository.count());
    }

    private User saveUser(String prefix, String fullName, Role role) {
        long nationalId = FIXTURE_SEQUENCE.incrementAndGet();
        User user = new User(prefix + "@example.com", "$2a$10$integration.test.hash", fullName,
                Long.toString(nationalId), role);
        user.setPhone(String.format("0912%07d", nationalId % 10_000_000L));
        user.setPasswordChangedAt(NOW);
        return userRepository.saveAndFlush(user);
    }

    private Doctor saveDoctor(User user, Specialty specialty, City city, boolean verified,
                              boolean accepting, String license) {
        Doctor entity = new Doctor(user, specialty, license);
        entity.setVerificationStatus(verified ? DoctorVerificationStatus.VERIFIED
                : DoctorVerificationStatus.PENDING);
        if (verified) {
            entity.setVerifiedAt(NOW);
        }
        entity.setAcceptingBookings(accepting);
        entity.setFeeInPerson(new BigDecimal("500000"));
        entity.setFeeVirtual(new BigDecimal("400000"));
        entity.setAddress(new Address(city, "منطقه ۳", "خیابان ولیعصر", "1234567890", null, null));
        return doctorRepository.saveAndFlush(entity);
    }

    private AvailabilitySlot saveSlot(Doctor owner, Instant start, Instant end) {
        AvailabilitySlot entity = new AvailabilitySlot(owner, start, end,
                SlotSessionType.IN_PERSON);
        entity.setOpen(true);
        entity.setLocationAddress("کلینیک تهران");
        return slotRepository.saveAndFlush(entity);
    }

    private City city(String name) {
        return cityRepository.findAll().stream()
                .filter(city -> name.equals(city.getName()))
                .findFirst().orElseThrow();
    }

    private void stubToken(String token, Long userId, RoleName role) {
        lenient().when(accessTokenIssuer.verify(eq(token), any())).thenReturn(Optional.of(
                new JwtAccessTokenIssuer.TokenClaims(userId, role, NOW.plusSeconds(900))));
    }

    private static RequestPostProcessor asPatient(String token) {
        return request -> {
            addBearer(request, token);
            addCsrf(request);
            return request;
        };
    }

    private static RequestPostProcessor bearerOnly(String token) {
        return request -> {
            addBearer(request, token);
            return request;
        };
    }

    private static RequestPostProcessor csrfOnly() {
        return request -> {
            addCsrf(request);
            return request;
        };
    }

    private static void addBearer(MockHttpServletRequest request, String token) {
        request.addHeader("Authorization", "Bearer " + token);
    }

    private static void addCsrf(MockHttpServletRequest request) {
        request.addHeader("X-XSRF-TOKEN", CSRF);
        request.setCookies(new jakarta.servlet.http.Cookie("XSRF-TOKEN", CSRF));
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}

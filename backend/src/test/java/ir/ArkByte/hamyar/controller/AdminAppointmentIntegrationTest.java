package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.auth.service.AccessTokenStore;
import ir.ArkByte.hamyar.auth.service.JwtAccessTokenIssuer;
import ir.ArkByte.hamyar.common.security.ActiveUserDirectory;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.RoleRepository;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;

/**
 * Full HTTP journey of the administrator appointment list over the real security chain, service and
 * database: a real ADMIN token receives the page, and the status and start-window filters are
 * applied by the database, not by a mock.
 */
@SpringBootTest(properties = {
        "hamyar.payment.mock.enabled=true",
        "hamyar.reminder.dispatch-initial-delay-ms=3600000",
        "hamyar.reminder.dispatch-interval-ms=3600000"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminAppointmentIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-15T09:00:00Z");
    private static final Instant DAY = Instant.parse("2035-03-01T09:00:00Z");
    private static final String CSRF = "integration-csrf-token";
    private static final String TOKEN_ADMIN = "integration-admin-appointment-token";

    @Autowired private MockMvc mockMvc;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpecialtyRepository specialtyRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private AppointmentRepository appointmentRepository;

    @MockitoBean private JwtAccessTokenIssuer accessTokenIssuer;
    @MockitoBean private AccessTokenStore accessTokenStore;
    @MockitoBean private ActiveUserDirectory activeUserDirectory;
    @MockitoBean private Clock clock;

    private User admin;
    private User patient;
    private Doctor doctor;
    private Appointment confirmed;
    private Appointment completed;
    private Appointment cancelled;

    @BeforeEach
    void setUp() {
        lenient().when(clock.instant()).thenReturn(NOW);
        lenient().when(accessTokenStore.isActive(anyString())).thenReturn(true);
        lenient().when(activeUserDirectory.isActive(any())).thenReturn(true);
        lenient().when(activeUserDirectory.isActive((Long) any())).thenReturn(true);

        String suffix = Long.toString(System.nanoTime());
        Role adminRole = roleRepository.findByName(RoleName.ADMIN)
                .orElseGet(() -> roleRepository.save(new Role((short) 4, RoleName.ADMIN)));
        Role patientRole = roleRepository.findByName(RoleName.PATIENT)
                .orElseGet(() -> roleRepository.save(new Role((short) 1, RoleName.PATIENT)));
        Role doctorRole = roleRepository.findByName(RoleName.DOCTOR)
                .orElseGet(() -> roleRepository.save(new Role((short) 3, RoleName.DOCTOR)));

        admin = user("admin-appt-" + suffix + "@example.com", "مدیر نوبت‌ها", adminRole);
        patient = user("admin-appt-patient-" + suffix + "@example.com", "سارا محمدی",
                patientRole);
        User doctorUser = user("admin-appt-doctor-" + suffix + "@example.com",
                "دکتر مریم احمدی", doctorRole);
        Specialty specialty = specialtyRepository.save(new Specialty("قلب " + suffix));
        doctor = doctorRepository.save(new Doctor(doctorUser, specialty,
                "LIC-ADMIN-APPT-" + suffix));

        confirmed = appointment(patient, doctor, DAY, AppointmentStatus.CONFIRMED);
        completed = appointment(patient, doctor, DAY.plusSeconds(86400),
                AppointmentStatus.COMPLETED);
        cancelled = appointment(patient, doctor, DAY.plusSeconds(2 * 86400),
                AppointmentStatus.CANCELLED);

        lenient().when(accessTokenIssuer.verify(eq(TOKEN_ADMIN), any()))
                .thenReturn(Optional.of(new JwtAccessTokenIssuer.TokenClaims(admin.getId(),
                        RoleName.ADMIN, NOW.plusSeconds(900))));
    }

    @Test
    @DisplayName("admin page shows the patient summary and the filters run on the database")
    void adminListReturnsPageAndAppliesFilters() throws Exception {
        // No filter: all three appointments of this patient come back with the patient block.
        mockMvc.perform(as(get("/admin/appointments").param("patientId",
                        patient.getId().toString()), TOKEN_ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalPages").value(1));

        // Status filter: only the CONFIRMED row.
        mockMvc.perform(as(get("/admin/appointments")
                        .param("patientId", patient.getId().toString())
                        .param("status", "CONFIRMED"), TOKEN_ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(confirmed.getId().intValue()))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].patient.name").value("سارا محمدی"))
                .andExpect(jsonPath("$.content[0].doctor.name").value("دکتر مریم احمدی"));

        // Repeated status filter: CONFIRMED and CANCELLED rows.
        mockMvc.perform(as(get("/admin/appointments")
                        .param("patientId", patient.getId().toString())
                        .param("status", "CONFIRMED")
                        .param("status", "CANCELLED"), TOKEN_ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$.content[1].status").value("CONFIRMED"));

        // Start window [from, to): the row at exactly `to` is excluded by the database.
        mockMvc.perform(as(get("/admin/appointments")
                        .param("patientId", patient.getId().toString())
                        .param("from", DAY.toString())
                        .param("to", DAY.plusSeconds(86400).toString()), TOKEN_ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(confirmed.getId().intValue()));

        // Doctor filter: only this doctor's rows of the selected status.
        mockMvc.perform(as(get("/admin/appointments")
                        .param("doctorId", doctor.getId().toString())
                        .param("status", "COMPLETED"), TOKEN_ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(completed.getId().intValue()));
    }

    private User user(String email, String fullName, Role role) {
        String suffix = Long.toString(System.nanoTime());
        String digits = String.format("%09d",
                Math.floorMod(Long.parseLong(suffix.substring(Math.max(0, suffix.length() - 9))),
                        1_000_000_000L));
        User user = new User(email, "$2a$10$hash", fullName, "00" + digits.substring(1, 9),
                role);
        user.setPhone("09" + digits);
        user.setPasswordChangedAt(NOW);
        return userRepository.save(user);
    }

    private Appointment appointment(User owner, Doctor ownerDoctor, Instant startAt,
                                    AppointmentStatus status) {
        AvailabilitySlot slot = slotRepository.save(new AvailabilitySlot(ownerDoctor, startAt,
                startAt.plusSeconds(1800), SlotSessionType.VIRTUAL));
        slot.setMeetingUrl("https://meet.jit.si/hamyar-admin-appt-" + startAt.toEpochMilli());
        slotRepository.save(slot);
        Appointment appointment = new Appointment(owner, ownerDoctor, slot, startAt,
                startAt.plusSeconds(1800), ConsultationType.VIRTUAL);
        appointment.setStatus(status);
        if (status == AppointmentStatus.CANCELLED) {
            appointment.setCancelledAt(startAt.minusSeconds(3600));
        }
        return appointmentRepository.save(appointment);
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String token) {
        return builder.header("Authorization", "Bearer " + token)
                .header("X-XSRF-TOKEN", CSRF)
                .cookie(new Cookie("XSRF-TOKEN", CSRF));
    }
}

package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.admin.service.AdminAppointmentService;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

/** Read rules of {@link AdminAppointmentService}. */
@ExtendWith(MockitoExtension.class)
class AdminAppointmentServiceTest {

    @Mock private AppointmentRepository appointmentRepository;

    private AdminAppointmentService adminAppointmentService;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        adminAppointmentService = new AdminAppointmentService(appointmentRepository,
                new AppointmentMapper(new DoctorMapper()));
        User patient = TestFixtures.user(41L, RoleName.PATIENT);
        User doctorUser = TestFixtures.user(20L, RoleName.DOCTOR);
        Specialty specialty = TestFixtures.specialty(3, "Cardiology");
        Doctor doctor = TestFixtures.doctor(12L, doctorUser, specialty);
        AvailabilitySlot slot = TestFixtures.slot(345L, doctor);
        appointment = TestFixtures.appointment(501L, patient, doctor, slot, null);
    }

    @Test
    @DisplayName("the admin page includes the patient summary and the page metadata")
    void listIncludesPatientSummary() {
        Pageable pageable = PageRequest.of(0, 20);
        when(appointmentRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(appointment), pageable, 1));

        PageResponse<AppointmentSummaryResponse> page = adminAppointmentService.list(null, null,
                null, null, null, pageable);

        assertEquals(1, page.content().size());
        assertEquals(0, page.page());
        assertEquals(20, page.size());
        assertEquals(1, page.totalElements());
        assertEquals(1, page.totalPages());
        AppointmentSummaryResponse item = page.content().get(0);
        assertEquals(501L, item.id());
        assertNotNull(item.patient());
        assertEquals("کاربر 41", item.patient().name());
        assertNotNull(item.doctor());
    }

    @Test
    @DisplayName("all filters and the pageable are forwarded to the repository")
    void listForwardsFiltersAndPageable() {
        Pageable pageable = PageRequest.of(1, 5);
        Instant from = Instant.parse("2026-11-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-01T00:00:00Z");
        List<AppointmentStatus> statuses = List.of(AppointmentStatus.CONFIRMED);
        when(appointmentRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        PageResponse<AppointmentSummaryResponse> page = adminAppointmentService.list(statuses,
                from, to, 41L, 12L, pageable);

        assertEquals(0, page.content().size());
        assertEquals(1, page.page());
        assertEquals(5, page.size());
        ArgumentCaptor<Specification<Appointment>> spec =
                ArgumentCaptor.forClass(Specification.class);
        verify(appointmentRepository).findAll(spec.capture(), eq(pageable));
        assertNotNull(spec.getValue());
    }
}

package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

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
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPaymentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentPaymentSummaryResolver;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

/** Read rules of {@link AdminAppointmentService}. */
@ExtendWith(MockitoExtension.class)
class AdminAppointmentServiceTest {

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private ReminderService reminderService;

    private AdminAppointmentService adminAppointmentService;
    private Appointment appointment;
    private User patient;

    @BeforeEach
    void setUp() {
        AppointmentMapper appointmentMapper = new AppointmentMapper(new DoctorMapper());
        adminAppointmentService = new AdminAppointmentService(appointmentRepository,
                appointmentMapper,
                new AppointmentPaymentSummaryResolver(paymentRepository, appointmentMapper),
                reminderService);
        patient = TestFixtures.user(41L, RoleName.PATIENT);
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

    @Test
    @DisplayName("detail includes the patient block, reminder ids and the payment summary")
    void detailIncludesPatientRemindersAndPayment() {
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        Payment payment = new Payment(patient, new java.math.BigDecimal("400000.00"), "نوبت", "MOCK");
        payment.approve(appointment.getDoctor().getUser(), "gateway-ref", TestFixtures.NOW);
        when(appointmentRepository.findById(501L)).thenReturn(Optional.of(appointment));
        when(reminderService.reminderIdsForAppointment(501L)).thenReturn(List.of(61L));
        when(paymentRepository.findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(501L), eq(PaymentPurpose.APPOINTMENT), anyList()))
                .thenReturn(Optional.of(payment));

        AppointmentResponse response = adminAppointmentService.detail(501L);

        assertEquals(501L, response.id().longValue());
        assertNotNull(response.doctor());
        assertNotNull(response.patient());
        assertEquals(41L, response.patient().id().longValue());
        assertEquals(List.of(61L), response.reminderIds());
        AppointmentPaymentSummaryResponse summary = response.payment();
        assertNotNull(summary);
        assertEquals(PaymentStatus.APPROVED, summary.status());
        assertEquals(TestFixtures.NOW, summary.paidAt());
        verify(appointmentRepository, org.mockito.Mockito.never()).save(any(Appointment.class));
    }

    @Test
    @DisplayName("detail has no payment summary when the appointment has no payment")
    void detailWithoutPaymentHasNullSummary() {
        when(appointmentRepository.findById(501L)).thenReturn(Optional.of(appointment));
        when(reminderService.reminderIdsForAppointment(501L)).thenReturn(List.of());
        when(paymentRepository.findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                eq(501L), eq(PaymentPurpose.APPOINTMENT), anyList()))
                .thenReturn(Optional.empty());
        when(paymentRepository.findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(
                501L, PaymentPurpose.APPOINTMENT)).thenReturn(Optional.empty());

        AppointmentResponse response = adminAppointmentService.detail(501L);

        assertNull(response.payment());
        assertEquals(List.of(), response.reminderIds());
        assertNotNull(response.patient());
    }

    @Test
    @DisplayName("an unknown appointment id is 404 RES-001")
    void detailMissingIsNotFound() {
        when(appointmentRepository.findById(999L)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,
                () -> adminAppointmentService.detail(999L));

        assertEquals("RES-001", exception.getCode());
        verify(reminderService, org.mockito.Mockito.never()).reminderIdsForAppointment(any());
    }
}

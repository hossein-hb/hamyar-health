package ir.ArkByte.hamyar.appointment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

@ExtendWith(MockitoExtension.class)
class AppointmentPaymentExpiryProcessorTest {

    private static final Instant NOW = Instant.parse("2035-06-01T10:00:00Z");
    private static final String DOCTOR_NAME = "دکتر مریم احمدی";

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private NotificationService notificationService;

    private AppointmentPaymentExpiryProcessor processor;
    private User patient;
    private User doctorUser;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        processor = new AppointmentPaymentExpiryProcessor(appointmentRepository, notificationService);
        patient = TestFixtures.user(1L, RoleName.PATIENT);
        doctorUser = TestFixtures.user(2L, RoleName.DOCTOR);
        doctorUser.setFullName(DOCTOR_NAME);
        Doctor doctor = TestFixtures.doctor(10L, doctorUser, TestFixtures.specialty(3, "قلب"));
        AvailabilitySlot slot = TestFixtures.slot(20L, doctor);
        appointment = TestFixtures.appointment(501L, patient, doctor, slot, null);
        appointment.setStatus(AppointmentStatus.PENDING_PAYMENT);
        appointment.setPaymentExpiresAt(NOW);
        appointment.snapshotPrice(new BigDecimal("400000.00"));
    }

    @Test
    @DisplayName("a hold before its deadline is left untouched")
    void dueExpiryLeavesFutureHoldUntouched() {
        appointment.setPaymentExpiresAt(NOW.plusSeconds(1));
        when(appointmentRepository.findByIdForUpdateSkipLocked(501L))
                .thenReturn(Optional.of(appointment));

        assertFalse(processor.expireDue(501L, NOW));
        assertEquals(AppointmentStatus.PENDING_PAYMENT, appointment.getStatus());
        verify(appointmentRepository, never()).saveAndFlush(appointment);
    }

    @Test
    @DisplayName("a hold exactly at and after its deadline becomes EXPIRED")
    void dueExpiryExpiresAtAndAfterDeadline() {
        when(appointmentRepository.findByIdForUpdateSkipLocked(501L))
                .thenReturn(Optional.of(appointment));

        assertTrue(processor.expireDue(501L, NOW));
        assertEquals(AppointmentStatus.EXPIRED, appointment.getStatus());
        assertNull(appointment.getPaymentExpiryNotifiedAt());
        verify(appointmentRepository).saveAndFlush(appointment);

        assertFalse(processor.expireDue(501L, NOW.plusSeconds(1)),
                "already expired rows are idempotent");
    }

    @Test
    @DisplayName("a hold after its deadline becomes EXPIRED")
    void dueExpiryExpiresAfterDeadline() {
        appointment.setPaymentExpiresAt(NOW.minusSeconds(1));
        when(appointmentRepository.findByIdForUpdateSkipLocked(501L))
                .thenReturn(Optional.of(appointment));

        assertTrue(processor.expireDue(501L, NOW));
        assertEquals(AppointmentStatus.EXPIRED, appointment.getStatus());
    }

    @Test
    @DisplayName("confirmed and cancelled appointments are not touched")
    void dueExpiryIgnoresOtherStatuses() {
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        when(appointmentRepository.findByIdForUpdateSkipLocked(501L))
                .thenReturn(Optional.of(appointment));
        assertFalse(processor.expireDue(501L, NOW));
        assertEquals(AppointmentStatus.CONFIRMED, appointment.getStatus());

        appointment.setStatus(AppointmentStatus.CANCELLED);
        assertFalse(processor.expireDue(501L, NOW));
        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        verify(appointmentRepository, never()).saveAndFlush(appointment);
    }

    @Test
    @DisplayName("a locked-elsewhere row is skipped")
    void lockedRowIsSkipped() {
        when(appointmentRepository.findByIdForUpdateSkipLocked(501L)).thenReturn(Optional.empty());

        assertFalse(processor.expireDue(501L, NOW));
        verify(appointmentRepository, never()).saveAndFlush(appointment);
    }

    @Test
    @DisplayName("expired appointment creates one patient notification and marks it notified")
    void notifyExpiredCreatesOnePatientNotification() {
        appointment.setStatus(AppointmentStatus.EXPIRED);
        when(appointmentRepository.findByIdForUpdateSkipLocked(501L))
                .thenReturn(Optional.of(appointment));

        assertTrue(processor.notifyExpired(501L, NOW));

        verify(notificationService).notifyAppointment(eq(patient),
                eq(NotificationType.APPOINTMENT_PAYMENT_EXPIRED),
                eq(AppointmentPaymentExpiryProcessor.EXPIRY_NOTIFICATION_TITLE),
                argThat(body -> body.contains(DOCTOR_NAME)
                        && body.contains("پرداخت‌نشدن")
                        && !body.contains("400000")),
                eq(501L),
                eq(appointment.getStartAt()));
        assertEquals(NOW, appointment.getPaymentExpiryNotifiedAt());
        verify(appointmentRepository).saveAndFlush(appointment);

        assertFalse(processor.notifyExpired(501L, NOW),
                "an already notified appointment produces no second notification");
        verify(notificationService).notifyAppointment(eq(patient),
                eq(NotificationType.APPOINTMENT_PAYMENT_EXPIRED),
                eq(AppointmentPaymentExpiryProcessor.EXPIRY_NOTIFICATION_TITLE),
                argThat(body -> body.contains(DOCTOR_NAME)),
                eq(501L),
                eq(appointment.getStartAt()));
    }

    @Test
    @DisplayName("lazy-expired appointment still gets notified once")
    void lazyExpiredAppointmentIsNotified() {
        appointment.setStatus(AppointmentStatus.EXPIRED);
        appointment.setPaymentExpiresAt(NOW.minusSeconds(30));
        when(appointmentRepository.findByIdForUpdateSkipLocked(501L))
                .thenReturn(Optional.of(appointment));

        assertTrue(processor.notifyExpired(501L, NOW));
        verify(notificationService).notifyAppointment(eq(patient),
                eq(NotificationType.APPOINTMENT_PAYMENT_EXPIRED),
                eq(AppointmentPaymentExpiryProcessor.EXPIRY_NOTIFICATION_TITLE),
                argThat(body -> body.contains(DOCTOR_NAME)),
                eq(501L),
                eq(appointment.getStartAt()));
    }

    @Test
    @DisplayName("a failed notification leaves the marker unset for the next retry")
    void failedNotificationDoesNotSetMarker() {
        appointment.setStatus(AppointmentStatus.EXPIRED);
        when(appointmentRepository.findByIdForUpdateSkipLocked(501L))
                .thenReturn(Optional.of(appointment));
        doThrow(new IllegalStateException("notification insert failed"))
                .when(notificationService).notifyAppointment(eq(patient),
                        eq(NotificationType.APPOINTMENT_PAYMENT_EXPIRED),
                        eq(AppointmentPaymentExpiryProcessor.EXPIRY_NOTIFICATION_TITLE),
                        argThat(body -> body.contains(DOCTOR_NAME)),
                        eq(501L),
                        eq(appointment.getStartAt()));

        assertThrows(IllegalStateException.class, () -> processor.notifyExpired(501L, NOW));
        assertNull(appointment.getPaymentExpiryNotifiedAt());
        verify(appointmentRepository, never()).saveAndFlush(appointment);
    }
}

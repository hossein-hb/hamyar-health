package ir.ArkByte.hamyar.appointment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import ir.ArkByte.hamyar.appointment.config.AppointmentPaymentExpiryProperties;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.service.PaymentService;

@ExtendWith(MockitoExtension.class)
class AppointmentPaymentExpiryServiceTest {

    private static final Instant NOW = Instant.parse("2035-06-01T10:00:00Z");

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private AppointmentPaymentExpiryProcessor processor;
    @Mock private PaymentService paymentService;

    private AppointmentPaymentExpiryProperties properties;
    private AppointmentPaymentExpiryService service;

    @BeforeEach
    void setUp() {
        properties = new AppointmentPaymentExpiryProperties();
        properties.setBatchSize(2);
        service = new AppointmentPaymentExpiryService(appointmentRepository, paymentRepository,
                processor, paymentService, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("one pass uses the batch size and fixed clock for both appointment phases")
    void passUsesConfiguredBatchAndFixedClock() {
        when(appointmentRepository.findDuePendingPaymentIds(NOW, PageRequest.of(0, 2)))
                .thenReturn(List.of(1L, 2L));
        when(appointmentRepository.findExpiredPendingNotificationIds(PageRequest.of(0, 2)))
                .thenReturn(List.of(3L));
        when(paymentRepository.findPendingGatewayPaymentIdsForClosedAppointments(PageRequest.of(0, 2)))
                .thenReturn(List.of(10L));
        when(processor.expireDue(1L, NOW)).thenReturn(true);
        when(processor.expireDue(2L, NOW)).thenReturn(false);
        when(processor.notifyExpired(3L, NOW)).thenReturn(true);
        when(paymentService.expirePending(10L)).thenReturn(true);

        var result = service.runOnce();

        assertEquals(new AppointmentPaymentExpiryService.ExpiryRunResult(1, 1, 1), result);
        assertTrue(result.hadWork());
        verify(processor).expireDue(1L, NOW);
        verify(processor).expireDue(2L, NOW);
        verify(processor).notifyExpired(3L, NOW);
        verify(paymentService).expirePending(10L);
    }

    @Test
    @DisplayName("an empty pass does no work and stays quiet")
    void emptyPassHasNoWork() {
        when(appointmentRepository.findDuePendingPaymentIds(NOW, PageRequest.of(0, 2)))
                .thenReturn(List.of());
        when(appointmentRepository.findExpiredPendingNotificationIds(PageRequest.of(0, 2)))
                .thenReturn(List.of());
        when(paymentRepository.findPendingGatewayPaymentIdsForClosedAppointments(PageRequest.of(0, 2)))
                .thenReturn(List.of());

        var result = service.runOnce();

        assertFalse(result.hadWork());
        assertEquals(0, result.expiredAppointments());
        assertEquals(0, result.notifications());
        assertEquals(0, result.expiredPayments());
    }

    @Test
    @DisplayName("a failure in one appointment does not stop the rest of the expiry batch")
    void expiryFailureIsIsolated() {
        when(appointmentRepository.findDuePendingPaymentIds(NOW, PageRequest.of(0, 2)))
                .thenReturn(List.of(1L, 2L));
        when(appointmentRepository.findExpiredPendingNotificationIds(PageRequest.of(0, 2)))
                .thenReturn(List.of());
        when(paymentRepository.findPendingGatewayPaymentIdsForClosedAppointments(PageRequest.of(0, 2)))
                .thenReturn(List.of());
        doThrow(new IllegalStateException("row failed")).when(processor).expireDue(1L, NOW);
        when(processor.expireDue(2L, NOW)).thenReturn(true);

        var result = service.runOnce();

        assertEquals(1, result.expiredAppointments());
        verify(processor).expireDue(2L, NOW);
    }

    @Test
    @DisplayName("a failure in one notification does not stop the rest of the notification batch")
    void notificationFailureIsIsolated() {
        when(appointmentRepository.findDuePendingPaymentIds(NOW, PageRequest.of(0, 2)))
                .thenReturn(List.of());
        when(appointmentRepository.findExpiredPendingNotificationIds(PageRequest.of(0, 2)))
                .thenReturn(List.of(3L, 4L));
        when(paymentRepository.findPendingGatewayPaymentIdsForClosedAppointments(PageRequest.of(0, 2)))
                .thenReturn(List.of());
        doThrow(new IllegalStateException("notification failed")).when(processor).notifyExpired(3L, NOW);
        when(processor.notifyExpired(4L, NOW)).thenReturn(true);

        var result = service.runOnce();

        assertEquals(1, result.notifications());
        verify(processor).notifyExpired(4L, NOW);
    }

    @Test
    @DisplayName("a failure in one stale gateway payment does not stop the rest")
    void paymentExpiryFailureIsIsolated() {
        when(appointmentRepository.findDuePendingPaymentIds(NOW, PageRequest.of(0, 2)))
                .thenReturn(List.of());
        when(appointmentRepository.findExpiredPendingNotificationIds(PageRequest.of(0, 2)))
                .thenReturn(List.of());
        when(paymentRepository.findPendingGatewayPaymentIdsForClosedAppointments(PageRequest.of(0, 2)))
                .thenReturn(List.of(10L, 11L, 12L));
        when(paymentService.expirePending(10L)).thenReturn(true);
        doThrow(new IllegalStateException("payment lock failed")).when(paymentService).expirePending(11L);
        when(paymentService.expirePending(12L)).thenReturn(false);

        var result = service.runOnce();

        assertEquals(1, result.expiredPayments());
        verify(paymentService).expirePending(12L);
    }
}

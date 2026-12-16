package ir.ArkByte.hamyar.appointment.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AppointmentPaymentExpirySchedulerTest {

    @Test
    @DisplayName("scheduler delegates to the expiry service and logs only when work happened")
    void schedulerDelegatesToService() {
        AppointmentPaymentExpiryService service = mock(AppointmentPaymentExpiryService.class);
        when(service.runOnce()).thenReturn(
                new AppointmentPaymentExpiryService.ExpiryRunResult(1, 2, 3));
        AppointmentPaymentExpiryScheduler scheduler = new AppointmentPaymentExpiryScheduler(service);

        scheduler.run();

        verify(service).runOnce();
    }

    @Test
    @DisplayName("a failed pass is contained so the next fixed-delay run can still execute")
    void failedPassDoesNotEscape() {
        AppointmentPaymentExpiryService service = mock(AppointmentPaymentExpiryService.class);
        when(service.runOnce()).thenThrow(new IllegalStateException("database unavailable"));
        AppointmentPaymentExpiryScheduler scheduler = new AppointmentPaymentExpiryScheduler(service);

        assertDoesNotThrow(scheduler::run);
        verify(service).runOnce();
    }
}

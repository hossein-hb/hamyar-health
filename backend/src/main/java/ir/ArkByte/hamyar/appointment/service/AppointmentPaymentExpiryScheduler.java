package ir.ArkByte.hamyar.appointment.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled entry point of the payment-expiry worker.
 *
 * <p>When {@code hamyar.appointment.payment-expiry.enabled=false} this component is not created,
 * so no scheduled task exists. The scheduler logs a summary only for passes that changed something;
 * empty passes stay quiet.</p>
 */
@Component
@ConditionalOnProperty(prefix = "hamyar.appointment.payment-expiry", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class AppointmentPaymentExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(AppointmentPaymentExpiryScheduler.class);

    private final AppointmentPaymentExpiryService expiryService;

    public AppointmentPaymentExpiryScheduler(AppointmentPaymentExpiryService expiryService) {
        this.expiryService = expiryService;
    }

    @Scheduled(fixedDelayString = "${hamyar.appointment.payment-expiry.scan-interval-ms:30000}")
    public void run() {
        try {
            AppointmentPaymentExpiryService.ExpiryRunResult result = expiryService.runOnce();
            if (result.hadWork()) {
                log.info("appointment payment expiry run: expiredAppointments={}, notifications={}, "
                                + "expiredPayments={}",
                        result.expiredAppointments(), result.notifications(), result.expiredPayments());
            }
        } catch (RuntimeException exception) {
            log.error("appointment payment expiry run failed: {}", exception.getClass().getSimpleName());
        }
    }
}

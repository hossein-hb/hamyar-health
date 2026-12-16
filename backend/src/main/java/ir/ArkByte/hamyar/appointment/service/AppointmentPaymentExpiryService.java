package ir.ArkByte.hamyar.appointment.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import ir.ArkByte.hamyar.appointment.config.AppointmentPaymentExpiryProperties;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.service.PaymentService;

/**
 * Runs one pass of the payment-expiry scheduler with a fixed Clock.
 *
 * <p>Phase 1 expires due {@code PENDING_PAYMENT} appointments. Phase 2 notifies patients of
 * {@code EXPIRED} rows that have no notification marker yet (both scheduler-expired and lazy-expired
 * rows). Phase 3 expires pending gateway payment attempts whose appointment is already expired or
 * cancelled; the verified late-callback path still captures and fully refunds them.</p>
 *
 * <p>Every row is handled in a separate transaction by {@link AppointmentPaymentExpiryProcessor} or
 * {@link PaymentService}, so a failure is isolated and retried in the next pass. Logs contain only
 * ids and exception class names.</p>
 */
@Service
public class AppointmentPaymentExpiryService {

    private static final Logger log = LoggerFactory.getLogger(AppointmentPaymentExpiryService.class);

    private final AppointmentRepository appointmentRepository;
    private final PaymentRepository paymentRepository;
    private final AppointmentPaymentExpiryProcessor processor;
    private final PaymentService paymentService;
    private final AppointmentPaymentExpiryProperties properties;
    private final Clock clock;

    public AppointmentPaymentExpiryService(AppointmentRepository appointmentRepository,
                                           PaymentRepository paymentRepository,
                                           AppointmentPaymentExpiryProcessor processor,
                                           PaymentService paymentService,
                                           AppointmentPaymentExpiryProperties properties,
                                           Clock clock) {
        this.appointmentRepository = appointmentRepository;
        this.paymentRepository = paymentRepository;
        this.processor = processor;
        this.paymentService = paymentService;
        this.properties = properties;
        this.clock = clock;
    }

    /** One scheduler pass; safe to call again or from several instances at the same time. */
    public ExpiryRunResult runOnce() {
        Instant now = clock.instant();
        int batchSize = properties.getBatchSize();

        int expiredAppointments = expireDueAppointments(now, batchSize);
        int notifications = notifyExpiredAppointments(now, batchSize);
        int expiredPayments = expireStaleGatewayPayments(batchSize);
        return new ExpiryRunResult(expiredAppointments, notifications, expiredPayments);
    }

    private int expireDueAppointments(Instant now, int batchSize) {
        List<Long> dueIds = appointmentRepository.findDuePendingPaymentIds(
                now, PageRequest.of(0, batchSize));
        int expired = 0;
        for (Long appointmentId : dueIds) {
            try {
                if (processor.expireDue(appointmentId, now)) {
                    expired++;
                }
            } catch (RuntimeException exception) {
                log.warn("appointment {} expiry failed: {}", appointmentId,
                        exception.getClass().getSimpleName());
            }
        }
        return expired;
    }

    private int notifyExpiredAppointments(Instant now, int batchSize) {
        List<Long> pendingIds = appointmentRepository.findExpiredPendingNotificationIds(
                PageRequest.of(0, batchSize));
        int notified = 0;
        for (Long appointmentId : pendingIds) {
            try {
                if (processor.notifyExpired(appointmentId, now)) {
                    notified++;
                }
            } catch (RuntimeException exception) {
                log.warn("appointment {} expiry notification failed: {}", appointmentId,
                        exception.getClass().getSimpleName());
            }
        }
        return notified;
    }

    private int expireStaleGatewayPayments(int batchSize) {
        List<Long> paymentIds = paymentRepository
                .findPendingGatewayPaymentIdsForClosedAppointments(PageRequest.of(0, batchSize));
        int expired = 0;
        for (Long paymentId : paymentIds) {
            try {
                if (paymentService.expirePending(paymentId)) {
                    expired++;
                }
            } catch (RuntimeException exception) {
                log.warn("payment {} expiry failed: {}", paymentId,
                        exception.getClass().getSimpleName());
            }
        }
        return expired;
    }

    /** Counts of one pass; {@link #hadWork()} suppresses empty-round log noise. */
    public record ExpiryRunResult(int expiredAppointments, int notifications, int expiredPayments) {

        public boolean hadWork() {
            return expiredAppointments > 0 || notifications > 0 || expiredPayments > 0;
        }
    }
}

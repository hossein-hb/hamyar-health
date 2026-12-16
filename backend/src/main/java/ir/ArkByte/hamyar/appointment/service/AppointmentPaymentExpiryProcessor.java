package ir.ArkByte.hamyar.appointment.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.service.NotificationService;

/**
 * One appointment per transaction for the payment-expiry scheduler.
 *
 * <p>Every method locks the appointment row first with {@code FOR UPDATE SKIP LOCKED}, so a row
 * that a concurrent payment already holds is skipped and retried in a later round instead of
 * blocking or deadlocking. After the lock, the state is checked again: another instance, a
 * payment, or a cancellation may have changed the row since the candidate query ran.</p>
 */
@Service
public class AppointmentPaymentExpiryProcessor {

    public static final String EXPIRY_NOTIFICATION_TITLE = "مهلت پرداخت نوبت تمام شد";

    private final AppointmentRepository appointmentRepository;
    private final NotificationService notificationService;

    public AppointmentPaymentExpiryProcessor(AppointmentRepository appointmentRepository,
                                             NotificationService notificationService) {
        this.appointmentRepository = appointmentRepository;
        this.notificationService = notificationService;
    }

    /**
     * Expires one due hold in its own transaction.
     *
     * @return true when this call moved the appointment from {@code PENDING_PAYMENT} to
     *         {@code EXPIRED}; false when it was locked elsewhere, already changed, or not due
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean expireDue(Long appointmentId, Instant now) {
        Appointment appointment = appointmentRepository.findByIdForUpdateSkipLocked(appointmentId)
                .orElse(null);
        if (appointment == null
                || appointment.getStatus() != AppointmentStatus.PENDING_PAYMENT
                || appointment.getPaymentExpiresAt() == null
                || now.isBefore(appointment.getPaymentExpiresAt())) {
            return false;
        }
        appointment.expire();
        appointmentRepository.saveAndFlush(appointment);
        return true;
    }

    /**
     * Creates the one patient expiry notification and records the marker in the same transaction.
     * A failure rolls both back, so the next round retries the appointment.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean notifyExpired(Long appointmentId, Instant now) {
        Appointment appointment = appointmentRepository.findByIdForUpdateSkipLocked(appointmentId)
                .orElse(null);
        if (appointment == null
                || appointment.getStatus() != AppointmentStatus.EXPIRED
                || appointment.getPaymentExpiresAt() == null
                || appointment.getPaymentExpiryNotifiedAt() != null) {
            return false;
        }
        String doctorName = appointment.getDoctor().getUser().getFullName();
        notificationService.notifyAppointment(appointment.getPatient(),
                NotificationType.APPOINTMENT_PAYMENT_EXPIRED,
                EXPIRY_NOTIFICATION_TITLE,
                expiryNotificationBody(doctorName),
                appointment.getId(),
                appointment.getStartAt());
        appointment.setPaymentExpiryNotifiedAt(now);
        appointmentRepository.saveAndFlush(appointment);
        return true;
    }

    /** Persian patient message without price or other financial details. */
    static String expiryNotificationBody(String doctorName) {
        return "رزرو نوبت شما با دکتر " + doctorName
                + " به‌دلیل پرداخت‌نشدن در مهلت تعیین‌شده لغو شد. می‌توانید دوباره نوبت رزرو کنید.";
    }
}

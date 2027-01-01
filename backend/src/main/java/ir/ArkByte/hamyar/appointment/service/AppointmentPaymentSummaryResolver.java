package ir.ArkByte.hamyar.appointment.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPaymentSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;

/**
 * Safe payment summary of one appointment, shared by the party view and the admin view.
 *
 * <p>Payment rows belong to one appointment ({@code payments.appointment_id} is immutable), so a
 * rescheduled replacement never inherits the predecessor's payment. A collected payment is
 * preferred over later failed or pending attempts; when none exists, the latest attempt is
 * reported with its real status. The read has no side effects.
 */
@Component
public class AppointmentPaymentSummaryResolver {

    private static final List<PaymentStatus> COLLECTED_PAYMENT_STATUSES = List.of(
            PaymentStatus.APPROVED, PaymentStatus.PARTIALLY_REFUNDED, PaymentStatus.REFUNDED);

    private final PaymentRepository paymentRepository;
    private final AppointmentMapper appointmentMapper;

    public AppointmentPaymentSummaryResolver(PaymentRepository paymentRepository,
                                             AppointmentMapper appointmentMapper) {
        this.paymentRepository = paymentRepository;
        this.appointmentMapper = appointmentMapper;
    }

    public AppointmentPaymentSummaryResponse resolve(Appointment appointment) {
        Long id = appointment.getId();
        if (id == null) {
            return null;
        }
        Optional<Payment> payment = paymentRepository
                .findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                        id, PaymentPurpose.APPOINTMENT, COLLECTED_PAYMENT_STATUSES);
        if (payment.isEmpty()) {
            payment = paymentRepository
                    .findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(
                            id, PaymentPurpose.APPOINTMENT);
        }
        return payment.map(appointmentMapper::toPaymentSummary).orElse(null);
    }
}

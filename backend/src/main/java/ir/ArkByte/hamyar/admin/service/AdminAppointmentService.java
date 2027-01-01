package ir.ArkByte.hamyar.admin.service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.AppointmentSpecifications;
import ir.ArkByte.hamyar.appointment.service.AppointmentPaymentSummaryResolver;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.reminder.service.ReminderService;

/**
 * Administrator appointment list. The read is side-effect free: it does not expire due
 * {@code PENDING_PAYMENT} holds, which stays the job of the expiry service and the scheduler.
 */
@Service
@Transactional(readOnly = true)
public class AdminAppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final AppointmentMapper appointmentMapper;
    private final AppointmentPaymentSummaryResolver paymentSummaryResolver;
    private final ReminderService reminderService;

    public AdminAppointmentService(AppointmentRepository appointmentRepository,
                                   AppointmentMapper appointmentMapper,
                                   AppointmentPaymentSummaryResolver paymentSummaryResolver,
                                   ReminderService reminderService) {
        this.appointmentRepository = appointmentRepository;
        this.appointmentMapper = appointmentMapper;
        this.paymentSummaryResolver = paymentSummaryResolver;
        this.reminderService = reminderService;
    }

    /** All appointments, optionally filtered by status, start window, patient or doctor. */
    public PageResponse<AppointmentSummaryResponse> list(Collection<AppointmentStatus> statuses,
                                                         Instant from, Instant to,
                                                         Long patientId, Long doctorId,
                                                         Pageable pageable) {
        Page<Appointment> page = appointmentRepository.findAll(
                AppointmentSpecifications.forAdmin(statuses, from, to, patientId, doctorId),
                pageable);
        return PageMapper.toPageResponse(page,
                appointment -> appointmentMapper.toSummary(appointment, true));
    }

    /**
     * Full detail of one appointment for an administrator, with the patient block, the reminder
     * ids and the safe payment summary. An unknown id is 404 RES-001. The read is side-effect
     * free: it does not expire due {@code PENDING_PAYMENT} holds.
     */
    public AppointmentResponse detail(Long appointmentId) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        List<Long> reminderIds = reminderService.reminderIdsForAppointment(appointment.getId());
        return appointmentMapper.toDoctorView(appointment, reminderIds,
                paymentSummaryResolver.resolve(appointment));
    }
}

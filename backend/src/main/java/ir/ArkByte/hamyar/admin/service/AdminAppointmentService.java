package ir.ArkByte.hamyar.admin.service;

import java.time.Instant;
import java.util.Collection;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.AppointmentSpecifications;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;

/**
 * Administrator appointment list. The read is side-effect free: it does not expire due
 * {@code PENDING_PAYMENT} holds, which stays the job of the expiry service and the scheduler.
 */
@Service
@Transactional(readOnly = true)
public class AdminAppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final AppointmentMapper appointmentMapper;

    public AdminAppointmentService(AppointmentRepository appointmentRepository,
                                   AppointmentMapper appointmentMapper) {
        this.appointmentRepository = appointmentRepository;
        this.appointmentMapper = appointmentMapper;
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
}

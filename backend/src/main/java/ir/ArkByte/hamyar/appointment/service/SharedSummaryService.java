package ir.ArkByte.hamyar.appointment.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.SharedSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;

/**
 * The assessment summary a patient explicitly shares with the doctor of one appointment
 * (Sprint 3: 3.4.15; NFR-03).
 *
 * <p>Two conditions must both hold: an assessment is linked and the sharing flag is set. Without
 * them the doctor gets {@code 403 AUTH-011} rather than a hint that data exists.</p>
 */
@Service
@Transactional(readOnly = true)
public class SharedSummaryService {

    private final AppointmentRepository appointmentRepository;
    private final AppointmentMapper appointmentMapper;

    public SharedSummaryService(AppointmentRepository appointmentRepository,
                                AppointmentMapper appointmentMapper) {
        this.appointmentRepository = appointmentRepository;
        this.appointmentMapper = appointmentMapper;
    }

    /** Sprint 3: GET /doctors/me/appointments/{id}/patient-summary. */
    public SharedSummaryResponse patientSummary(Long userId, Long appointmentId) {
        Appointment appointment = appointmentRepository.findByIdAndDoctorUserId(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        AiAssessment assessment = appointment.getAssessment();
        if (assessment == null || !appointment.isShareSummaryWithDoctor()) {
            throw new ForbiddenOperationException(
                    "بیمار خلاصه ارزیابی را با شما به اشتراک نگذاشته است");
        }
        return appointmentMapper.toSharedSummary(assessment);
    }
}

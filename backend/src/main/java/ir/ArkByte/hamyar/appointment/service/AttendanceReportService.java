package ir.ArkByte.hamyar.appointment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.AttendanceParticipantResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceReportResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceWebhookStateResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AttendanceReportStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.video.service.JaasAttendanceService;
import ir.ArkByte.hamyar.video.service.JaasParticipantAttendance;
import ir.ArkByte.hamyar.video.service.JaasSessionAttendance;
import ir.ArkByte.hamyar.video.service.JaasWebhookProcessingState;
import ir.ArkByte.hamyar.video.service.JaasWebhookProcessingStateService;

/**
 * The attendance report of one virtual visit (P2-08).
 *
 * <p>The numbers come from {@link JaasAttendanceService}, which P2-07 already owns: this service
 * adds the scheduled duration, the percentage, the report status and the access rule, and it
 * computes no interval of its own.</p>
 *
 * <p>Access uses the same rule as every other read of an appointment: the caller must be the
 * patient or the doctor of that appointment, resolved by the repository query, so a valid id alone
 * releases nothing. A caller who is neither is told that the appointment does not exist, which
 * matches the rest of the API and reveals nothing.</p>
 *
 * <p>The percentage is {@code attended / scheduled}, rounded once to two decimals at the boundary;
 * the calculation itself keeps the exact millisecond duration. It is not capped at 100, because a
 * participant can stay longer than the booked slot. When the scheduled duration is missing, zero or
 * negative, the percentage is {@code null} and the status is
 * {@link AttendanceReportStatus#NOT_CALCULABLE}.</p>
 *
 * <p>A complete report also needs a settled inbox: while a webhook event of the visit is queued, in
 * progress, waiting for a retry or failed for good, the stored connections are a lower bound and the
 * report says {@link AttendanceReportStatus#INCOMPLETE}. The state of the inbox is read before the
 * connections, so a connection that an attempt commits during the read is never counted as missing:
 * the later statement sees at least as much as the earlier one.</p>
 */
@Service
@Transactional(readOnly = true)
public class AttendanceReportService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** Two decimals are enough to read a percentage and keep the payload small. */
    private static final int PERCENTAGE_SCALE = 2;

    private final AppointmentRepository appointmentRepository;
    private final VirtualSessionRepository virtualSessionRepository;
    private final JaasAttendanceService attendanceService;
    private final JaasWebhookProcessingStateService webhookStateService;

    public AttendanceReportService(AppointmentRepository appointmentRepository,
                                   VirtualSessionRepository virtualSessionRepository,
                                   JaasAttendanceService attendanceService,
                                   JaasWebhookProcessingStateService webhookStateService) {
        this.appointmentRepository = appointmentRepository;
        this.virtualSessionRepository = virtualSessionRepository;
        this.attendanceService = attendanceService;
        this.webhookStateService = webhookStateService;
    }

    /**
     * The report of one appointment, for the doctor or the patient of that appointment.
     *
     * @throws ResourceNotFoundException       when the caller is not a party of the appointment
     * @throws BusinessRuleViolationException  when the appointment is not a video visit
     */
    @Transactional(readOnly = true)
    public AttendanceReportResponse report(Long userId, Long appointmentId) {
        Appointment appointment = appointmentRepository.findByIdForParty(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        if (appointment.getSessionType() != ConsultationType.VIRTUAL) {
            throw new BusinessRuleViolationException(
                    "این نوبت حضوری است و گزارش حضور ویدیویی ندارد");
        }

        VirtualSession session = virtualSessionRepository
                .findByAppointmentId(appointment.getId())
                .orElse(null);
        JaasWebhookProcessingState webhookState = session == null
                ? JaasWebhookProcessingState.none()
                : webhookStateService.stateOf(session.getId(), meetingUrlOf(session));
        JaasSessionAttendance attendance = session == null
                ? new JaasSessionAttendance(null, null, null, 0, 0)
                : attendanceService.summarise(session.getId());

        Duration scheduled = scheduledDuration(appointment);
        Long doctorUserId = appointment.getDoctor().getUser().getId();
        Long patientUserId = appointment.getPatient().getId();
        boolean twoDistinctParties = doctorUserId != null && patientUserId != null
                && !doctorUserId.equals(patientUserId);

        List<AttendanceParticipantResponse> participants = new ArrayList<>(2);
        if (twoDistinctParties) {
            participants.add(participant(attendance.doctor(), doctorUserId, RoleName.DOCTOR,
                    scheduled));
            participants.add(participant(attendance.patient(), patientUserId, RoleName.PATIENT,
                    scheduled));
        }

        return new AttendanceReportResponse(appointment.getId(),
                session == null ? null : session.getId(),
                appointment.getStartAt(),
                appointment.getEndAt(),
                scheduled == null ? null : scheduled.toSeconds(),
                status(session, attendance, scheduled, twoDistinctParties, webhookState),
                attendance.unresolvedConnectionCount(),
                webhookState(webhookState),
                List.copyOf(participants));
    }

    /**
     * The report status.
     *
     * <p>An open visit is never a final report: a later delivery can still add or close a
     * connection. The same holds for a connection that could not be counted or assigned, and for a
     * visit whose two sides are not distinct. When the scheduled duration is unusable, a percentage
     * cannot be computed at all, and that outranks the other limitations.</p>
     *
     * <p>A queued, owned, retried or finally failed event of the visit also makes the report
     * incomplete, because that event's data is not in the stored connections yet or never will be.
     * A terminal {@code IGNORED} event and a terminal {@code PROCESSED} event do not: they applied
     * what they had to apply, or had nothing to apply.</p>
     */
    private static AttendanceReportStatus status(VirtualSession session,
                                                 JaasSessionAttendance attendance,
                                                 Duration scheduled, boolean twoDistinctParties,
                                                 JaasWebhookProcessingState webhookState) {
        if (scheduled == null) {
            return AttendanceReportStatus.NOT_CALCULABLE;
        }
        boolean closed = session != null
                && (session.getStatus() == VirtualSessionStatus.COMPLETED
                || session.getStatus() == VirtualSessionStatus.CANCELLED);
        boolean incomplete = !closed
                || !twoDistinctParties
                || !webhookState.isSettled()
                || attendance.hasUnresolvedConnections()
                || hasIncomplete(attendance.doctor())
                || hasIncomplete(attendance.patient());
        return incomplete ? AttendanceReportStatus.INCOMPLETE : AttendanceReportStatus.COMPLETE;
    }

    private static boolean hasIncomplete(JaasParticipantAttendance attendance) {
        return attendance != null && attendance.hasIncompleteOrInvalidConnections();
    }

    /** The stored link of the session's slot: the room identity that its queued events carry. */
    private static String meetingUrlOf(VirtualSession session) {
        Appointment appointment = session.getAppointment();
        if (appointment == null || appointment.getSlot() == null) {
            return null;
        }
        return appointment.getSlot().getMeetingUrl();
    }

    /** Counts only; nothing about a single event leaves this layer. */
    private static AttendanceWebhookStateResponse webhookState(JaasWebhookProcessingState state) {
        return new AttendanceWebhookStateResponse(state.pendingCount(), state.processingCount(),
                state.retryWaitingCount(), state.failedCount(), state.processedCount(),
                state.ignoredCount());
    }

    /** One party of the report; a summary that P2-07 could not build becomes an empty one. */
    private static AttendanceParticipantResponse participant(JaasParticipantAttendance attendance,
                                                             Long userId, RoleName role,
                                                             Duration scheduled) {
        if (attendance == null) {
            attendance = new JaasParticipantAttendance(userId, role, null, null, Duration.ZERO,
                    0, 0, 0, 0, 0);
        }
        return new AttendanceParticipantResponse(role,
                attendance.firstJoinAt(),
                attendance.lastLeaveAt(),
                attendance.attendedDuration().toSeconds(),
                percentage(attendance.attendedDuration(), scheduled),
                attendance.connectionHistoryCount(),
                attendance.validCompletedCount(),
                attendance.openCount(),
                attendance.unknownJoinCount(),
                attendance.invalidCount());
    }

    /** {@code attended / scheduled * 100}, two decimals; {@code null} without a usable schedule. */
    private static BigDecimal percentage(Duration attended, Duration scheduled) {
        if (scheduled == null) {
            return null;
        }
        long scheduledMillis = scheduled.toMillis();
        if (scheduledMillis <= 0) {
            return null;
        }
        return BigDecimal.valueOf(attended.toMillis())
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(scheduledMillis), PERCENTAGE_SCALE, RoundingMode.HALF_UP);
    }

    /** The booked length, or {@code null} when the two edges do not form a positive duration. */
    private static Duration scheduledDuration(Appointment appointment) {
        if (appointment.getStartAt() == null || appointment.getEndAt() == null) {
            return null;
        }
        Duration scheduled = Duration.between(appointment.getStartAt(), appointment.getEndAt());
        return scheduled.isZero() || scheduled.isNegative() ? null : scheduled;
    }
}

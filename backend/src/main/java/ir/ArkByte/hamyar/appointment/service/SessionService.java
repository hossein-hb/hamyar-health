package ir.ArkByte.hamyar.appointment.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.SessionInfoResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest;
import ir.ArkByte.hamyar.appointment.api.dto.SessionMeetingResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.exception.SessionWindowException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.service.JaasRoomService;
import ir.ArkByte.hamyar.video.service.JaasTokenIssuer;
import ir.ArkByte.hamyar.video.service.SignedJaasToken;

/**
 * Virtual and in-person attendance details (Sprint 3: 3.5.9-3.5.10; NFR-04).
 *
 * <p>The join URL is only ever returned to the two parties of the appointment and only inside the
 * window that starts 15 minutes before the visit; the first fetch inside that window promotes the
 * scheduled session to {@code IN_PROGRESS} (ERD D21).</p>
 *
 * <p>When JaaS is enabled the response carries a token signed for exactly one room and for
 * exactly this caller: the doctor becomes the moderator, the patient does not. The room comes
 * from the slot or is rotated there; the client never sends a room, a user id or a role.
 * When JaaS is disabled the response keeps the persisted session data with null {@code joinUrl}
 * and {@code meeting}, so a stored link is never released as a joinable route.</p>
 */
@Service
@Transactional(readOnly = true)
public class SessionService {

    /** How early before the start the join link becomes available (API 3.5.9). */
    private static final Duration JOIN_WINDOW = Duration.ofMinutes(15);

    private final AppointmentRepository appointmentRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final VirtualSessionRepository virtualSessionRepository;
    private final AppointmentMapper appointmentMapper;
    private final Clock clock;
    private final JaasProperties jaasProperties;
    private final JaasTokenIssuer tokenIssuer;
    private final JaasRoomService roomService;

    public SessionService(AppointmentRepository appointmentRepository,
                          AvailabilitySlotRepository slotRepository,
                          VirtualSessionRepository virtualSessionRepository,
                          AppointmentMapper appointmentMapper, Clock clock,
                          JaasProperties jaasProperties, JaasTokenIssuer tokenIssuer,
                          JaasRoomService roomService) {
        this.appointmentRepository = appointmentRepository;
        this.slotRepository = slotRepository;
        this.virtualSessionRepository = virtualSessionRepository;
        this.appointmentMapper = appointmentMapper;
        this.clock = clock;
        this.jaasProperties = jaasProperties;
        this.tokenIssuer = tokenIssuer;
        this.roomService = roomService;
    }

    /** Sprint 3: GET /appointments/{id}/session - attendance data for a party of the visit. */
    @Transactional
    public SessionInfoResponse session(Long userId, Long appointmentId) {
        Appointment appointment = appointmentRepository.findByIdForParty(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        if (appointment.getStatus() != AppointmentStatus.PENDING
                && appointment.getStatus() != AppointmentStatus.CONFIRMED) {
            throw ConflictException.invalidState("این نوبت لغو یا تکمیل شده است");
        }
        if (appointment.getSessionType() == ConsultationType.IN_PERSON) {
            return appointmentMapper.toSessionInfo(appointment, false, null, null);
        }

        Instant now = clock.instant();
        Instant availableFrom = appointment.getStartAt().minus(JOIN_WINDOW);
        if (now.isBefore(availableFrom)) {
            throw new SessionWindowException("لینک جلسه از ۱۵ دقیقه پیش از شروع در دسترس است",
                    availableFrom);
        }
        if (now.isAfter(appointment.getEndAt())) {
            throw new SessionWindowException("زمان این جلسه به پایان رسیده است",
                    appointment.getStartAt());
        }
        startIfScheduled(appointment);
        if (!jaasProperties.isEnabled()) {
            return appointmentMapper.toSessionInfo(appointment, true, null, null);
        }
        return withMeeting(appointment, userId, now);
    }

    /**
     * The JaaS half of the response: room, one signed token and the caller's role in the visit.
     *
     * <p>The doctor is the moderator; the patient never is. Both values come from the appointment
     * row, not from the request.</p>
     */
    private SessionInfoResponse withMeeting(Appointment appointment, Long userId, Instant now) {
        AvailabilitySlot slot = appointment.getSlot();
        String room = roomService.roomFor(appointment);
        User doctor = appointment.getDoctor().getUser();
        boolean moderator = doctor.getId().equals(userId);
        User caller = moderator ? doctor : appointment.getPatient();
        SignedJaasToken token = tokenIssuer.issue(room, caller.getId(), caller.getFullName(), now,
                appointment.getEndAt(), moderator);
        SessionMeetingResponse meeting = new SessionMeetingResponse(jaasProperties.publicDomain(),
                jaasProperties.getAppId(), room, token.token(), token.expiresAt());
        return appointmentMapper.toSessionInfo(appointment, true,
                roomService.joinUrl(room), meeting);
    }

    /**
     * Sprint 3: PUT /appointments/{id}/session/link - the doctor replaces the video link.
     *
     * <p>When JaaS is disabled the link is stored on the slot but returned only as persisted
     * session data with null {@code joinUrl} and {@code meeting}. When JaaS is enabled the managed
     * room stays in place and the replacement is refused with 422 BIZ-010.</p>
     */
    @Transactional
    public SessionInfoResponse updateLink(Long userId, Long appointmentId,
                                          SessionLinkRequest request) {
        Appointment appointment = appointmentRepository.findByIdAndDoctorUserId(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        if (appointment.getSessionType() != ConsultationType.VIRTUAL) {
            throw new BusinessRuleViolationException("این نوبت حضوری است و لینک جلسه ندارد");
        }
        if (appointment.getStatus() != AppointmentStatus.CONFIRMED
                && appointment.getStatus() != AppointmentStatus.PENDING) {
            throw ConflictException.invalidState("این نوبت فعال نیست");
        }
        if (jaasProperties.isEnabled()) {
            // JaaS is the only meeting provider: a client-supplied room would not match the
            // signed room claim, so the managed room stays in place and the replacement is
            // refused instead of silently ignored.
            throw new BusinessRuleViolationException(
                    "اتاق جلسه به‌صورت خودکار ساخته می‌شود و قابل جایگزینی نیست");
        }
        AvailabilitySlot slot = appointment.getSlot();
        appointmentMapper.applySessionLink(slot, request);
        slotRepository.save(slot);
        return appointmentMapper.toSessionInfo(appointment, true, null, null);
    }

    /**
     * Booking hook: a virtual appointment gets its {@code SCHEDULED} session row (ERD D21).
     *
     * <p>The room is settled here, inside the booking transaction that already holds the slot lock,
     * so the join path normally only reads it. Without this a legacy or doctor-typed link would be
     * rotated by the first two concurrent joins, and one of the two tokens would name a room that is
     * no longer stored.</p>
     */
    @Transactional
    public void openIfVirtual(Appointment appointment) {
        if (appointment.getSessionType() != ConsultationType.VIRTUAL || appointment.getId() == null) {
            return;
        }
        // Hold the appointment row lock before creating the session or settling the room. This
        // keeps the lock order appointment, then slot for every room-settlement caller.
        Appointment locked = appointmentRepository.findByIdForUpdate(appointment.getId())
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        if (virtualSessionRepository.findByAppointmentId(locked.getId()).isEmpty()) {
            virtualSessionRepository.save(new VirtualSession(locked));
        }
        if (jaasProperties.isEnabled()) {
            roomService.roomFor(locked);
        }
    }

    /**
     * Cancellation and completion hook: closes the session row with the given final state.
     *
     * <p>The two final states need different timestamps, and the table constraint
     * {@code ck_vsessions_times} enforces them: a {@code CANCELLED} row carries no time at all,
     * while a {@code COMPLETED} row carries both. The rules live in
     * {@link VirtualSession#cancel()} and {@link VirtualSession#complete}, so every caller keeps
     * the row valid.</p>
     */
    @Transactional
    public void end(Appointment appointment, VirtualSessionStatus finalStatus) {
        if (appointment.getSessionType() != ConsultationType.VIRTUAL || appointment.getId() == null) {
            return;
        }
        virtualSessionRepository.findByAppointmentId(appointment.getId()).ifPresent(session -> {
            if (finalStatus == VirtualSessionStatus.CANCELLED) {
                session.cancel();
            } else if (finalStatus == VirtualSessionStatus.COMPLETED) {
                session.complete(clock.instant(), appointment.getStartAt());
            } else {
                return;
            }
            virtualSessionRepository.save(session);
        });
    }

    private void startIfScheduled(Appointment appointment) {
        virtualSessionRepository.findByAppointmentId(appointment.getId()).ifPresent(session -> {
            if (session.getStatus() == VirtualSessionStatus.SCHEDULED) {
                session.setStatus(VirtualSessionStatus.IN_PROGRESS);
                session.setStartedAt(clock.instant());
                virtualSessionRepository.save(session);
            }
        });
    }
}

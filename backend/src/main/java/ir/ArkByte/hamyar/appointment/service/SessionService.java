package ir.ArkByte.hamyar.appointment.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.SessionInfoResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest;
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

/**
 * Virtual and in-person attendance details (Sprint 3: 3.5.9-3.5.10; NFR-04).
 *
 * <p>The join URL is only ever returned to the two parties of the appointment and only inside the
 * window that starts 15 minutes before the visit; the first fetch inside that window promotes the
 * scheduled session to {@code IN_PROGRESS} (ERD D21).</p>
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

    public SessionService(AppointmentRepository appointmentRepository,
                          AvailabilitySlotRepository slotRepository,
                          VirtualSessionRepository virtualSessionRepository,
                          AppointmentMapper appointmentMapper, Clock clock) {
        this.appointmentRepository = appointmentRepository;
        this.slotRepository = slotRepository;
        this.virtualSessionRepository = virtualSessionRepository;
        this.appointmentMapper = appointmentMapper;
        this.clock = clock;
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
            return appointmentMapper.toSessionInfo(appointment, false, null);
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
        return appointmentMapper.toSessionInfo(appointment, true,
                appointment.getSlot().getMeetingUrl());
    }

    /** Sprint 3: PUT /appointments/{id}/session/link - the doctor replaces the video link. */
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
        AvailabilitySlot slot = appointment.getSlot();
        appointmentMapper.applySessionLink(slot, request);
        slotRepository.save(slot);
        return appointmentMapper.toSessionInfo(appointment, true, slot.getMeetingUrl());
    }

    /** Booking hook: a virtual appointment gets its {@code SCHEDULED} session row (ERD D21). */
    @Transactional
    public void openIfVirtual(Appointment appointment) {
        if (appointment.getSessionType() != ConsultationType.VIRTUAL || appointment.getId() == null) {
            return;
        }
        if (virtualSessionRepository.findByAppointmentId(appointment.getId()).isEmpty()) {
            virtualSessionRepository.save(new VirtualSession(appointment));
        }
    }

    /** Cancellation and completion hook: closes the session row with the given final state. */
    @Transactional
    public void end(Appointment appointment, VirtualSessionStatus finalStatus) {
        if (appointment.getSessionType() != ConsultationType.VIRTUAL || appointment.getId() == null) {
            return;
        }
        virtualSessionRepository.findByAppointmentId(appointment.getId()).ifPresent(session -> {
            session.setStatus(finalStatus);
            session.setEndedAt(clock.instant());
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

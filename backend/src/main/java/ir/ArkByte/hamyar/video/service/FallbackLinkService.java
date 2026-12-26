package ir.ArkByte.hamyar.video.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.FallbackLinkResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.video.config.FallbackLinkProperties;

/**
 * Shared fallback link (Google Meet URL) of a virtual appointment.
 *
 * <p>The doctor submits the URL; both the doctor and the patient can read the same persisted URL
 * and expiration. The link expires at the appointment end plus the configured margin, uses its
 * own configuration and clock, and does not depend on JaaS. The submitted URL is never logged or
 * echoed in an error.</p>
 */
@Service
@Transactional(readOnly = true)
public class FallbackLinkService {

    private static final String APPOINTMENT_NOT_FOUND = "نوبت یافت نشد";
    private static final String SESSION_NOT_FOUND = "جلسه این نوبت یافت نشد";
    private static final String FALLBACK_NOT_FOUND = "لینک جایگزین برای این نوبت ثبت نشده است";
    private static final String IN_PERSON_MESSAGE = "این نوبت حضوری است و لینک جلسه ندارد";
    private static final String NOT_ACTIVE_MESSAGE = "این نوبت فعال نیست";
    private static final String EXPIRED_MESSAGE = "لینک جایگزین این نوبت منقضی شده است";
    private static final String VALID_LINK_EXISTS_MESSAGE = "لینک جایگزین معتبری برای این نوبت وجود دارد";
    private static final String SUBMISSION_DEADLINE_MESSAGE = "مهلت ثبت لینک جایگزین این نوبت گذشته است";

    private final AppointmentRepository appointmentRepository;
    private final VirtualSessionRepository virtualSessionRepository;
    private final FallbackLinkProperties properties;
    private final Clock clock;
    private final GoogleMeetUrlValidator urlValidator;

    public FallbackLinkService(AppointmentRepository appointmentRepository,
                               VirtualSessionRepository virtualSessionRepository,
                               FallbackLinkProperties properties,
                               Clock clock,
                               GoogleMeetUrlValidator urlValidator) {
        this.appointmentRepository = appointmentRepository;
        this.virtualSessionRepository = virtualSessionRepository;
        this.properties = properties;
        this.clock = clock;
        this.urlValidator = urlValidator;
    }

    /**
     * Returns the persisted fallback link to a party of the appointment.
     *
     * <p>Allowed for {@code PENDING}, {@code CONFIRMED} and {@code COMPLETED} appointments, before
     * and after the start time, while the link has not expired. Cancelled, payment-pending and
     * expired appointments are rejected.</p>
     */
    public FallbackLinkResponse getFallbackLink(Long appointmentId, Long userId) {
        Appointment appointment = appointmentRepository.findByIdForParty(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(APPOINTMENT_NOT_FOUND));
        if (appointment.getSessionType() == ConsultationType.IN_PERSON) {
            throw new BusinessRuleViolationException(IN_PERSON_MESSAGE);
        }
        AppointmentStatus status = appointment.getStatus();
        if (status != AppointmentStatus.PENDING && status != AppointmentStatus.CONFIRMED
                && status != AppointmentStatus.COMPLETED) {
            throw ConflictException.invalidState(NOT_ACTIVE_MESSAGE);
        }
        VirtualSession session = virtualSessionRepository.findByAppointmentId(appointment.getId())
                .orElseThrow(() -> new ResourceNotFoundException(SESSION_NOT_FOUND));
        String url = session.getFallbackLinkUrl();
        Instant expiresAt = session.getFallbackLinkExpiresAt();
        if (url == null && expiresAt == null) {
            throw new ResourceNotFoundException(FALLBACK_NOT_FOUND);
        }
        if (url == null || expiresAt == null) {
            throw inconsistent(session);
        }
        if (!clock.instant().isBefore(expiresAt)) {
            throw new BusinessRuleViolationException(EXPIRED_MESSAGE);
        }
        return new FallbackLinkResponse(appointment.getId(), url, expiresAt);
    }

    /**
     * Stores the doctor's fallback URL use first-write-wins while a stored link is valid.
     *
     * <p>Submission and replacement are allowed only while {@code now < appointment.endAt}; at and
     * after the end time every submission or replacement is {@code 422 BIZ-010}. The appointment
     * row is locked first and the virtual session row second. An unexpired link is never
     * replaced: the exact same URL returns the stored values unchanged, a different URL is
     * {@code 409 BIZ-004}, and an expired link can be replaced with a recalculated expiration
     * only before the appointment end. A missing session is rejected; no session is created
     * here.</p>
     */
    @Transactional
    public FallbackLinkResponse submitFallbackLink(Long appointmentId, Long doctorUserId, String url) {
        Appointment appointment = appointmentRepository
                .findByIdAndDoctorUserIdForUpdate(appointmentId, doctorUserId)
                .orElseThrow(() -> new ResourceNotFoundException(APPOINTMENT_NOT_FOUND));
        if (appointment.getSessionType() == ConsultationType.IN_PERSON) {
            throw new BusinessRuleViolationException(IN_PERSON_MESSAGE);
        }
        AppointmentStatus status = appointment.getStatus();
        if (status != AppointmentStatus.PENDING && status != AppointmentStatus.CONFIRMED) {
            throw ConflictException.invalidState(NOT_ACTIVE_MESSAGE);
        }
        Instant now = clock.instant();
        if (!now.isBefore(appointment.getEndAt())) {
            throw new BusinessRuleViolationException(SUBMISSION_DEADLINE_MESSAGE);
        }
        VirtualSession session = virtualSessionRepository
                .findByAppointmentIdForUpdate(appointment.getId())
                .orElseThrow(() -> new ResourceNotFoundException(SESSION_NOT_FOUND));
        urlValidator.validate(url);

        String existingUrl = session.getFallbackLinkUrl();
        Instant existingExpiresAt = session.getFallbackLinkExpiresAt();

        if (existingUrl == null && existingExpiresAt == null) {
            return store(appointment, session, url);
        }
        if (existingUrl == null || existingExpiresAt == null) {
            throw inconsistent(session);
        }
        if (now.isBefore(existingExpiresAt)) {
            if (existingUrl.equals(url)) {
                return new FallbackLinkResponse(appointment.getId(), existingUrl, existingExpiresAt);
            }
            throw ConflictException.invalidState(VALID_LINK_EXISTS_MESSAGE);
        }
        return store(appointment, session, url);
    }

    private FallbackLinkResponse store(Appointment appointment, VirtualSession session, String url) {
        Instant expiresAt = appointment.getEndAt().plus(properties.getExpirationMargin());
        session.setFallbackLinkUrl(url);
        session.setFallbackLinkExpiresAt(expiresAt);
        virtualSessionRepository.save(session);
        return new FallbackLinkResponse(appointment.getId(), url, expiresAt);
    }

    private static IllegalStateException inconsistent(VirtualSession session) {
        return new IllegalStateException(
                "Virtual session " + session.getId() + " has an inconsistent fallback link pair");
    }
}

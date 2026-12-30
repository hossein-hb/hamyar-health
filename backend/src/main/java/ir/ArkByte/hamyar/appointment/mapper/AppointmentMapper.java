package ir.ArkByte.hamyar.appointment.mapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPaymentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.api.dto.CancelAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.CreateReviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.PatientSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.PersonRefResponse;
import ir.ArkByte.hamyar.appointment.api.dto.ReviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionInfoResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest;
import ir.ArkByte.hamyar.appointment.api.dto.SessionMeetingResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SharedSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SlotTimeResponse;
import ir.ArkByte.hamyar.appointment.api.dto.VoiceBookingResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.BookingProposal;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.assessment.api.dto.SuggestedSpecialtyResponse;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.user.domain.User;

/**
 * Stateless mappings of appointments, booking proposals and reviews.
 *
 * <p>Computed values are explicit parameters: the attendance block of the preview, reminder ids,
 * the join URL, the JaaS meeting block and whether they may be exposed inside the window (NFR-04),
 * and the doctor rating data. The mapper never reads the clock.
 *
 * <p>Requires fetched: {@code appointment.doctor.user}, {@code appointment.doctor.specialty},
 * {@code appointment.patient}, {@code appointment.slot}, {@code appointment.assessment},
 * {@code appointment.cancelledBy}, {@code appointment.rescheduledFrom} (id only),
 * {@code proposal.specialty}, {@code proposal.doctor.user}, {@code proposal.doctor.specialty} and
 * {@code proposal.slot}.
 */
@Component
public class AppointmentMapper {

    private final DoctorMapper doctorMapper;

    public AppointmentMapper(DoctorMapper doctorMapper) {
        this.doctorMapper = doctorMapper;
    }

    /** Appointment detail as the patient sees it: no patient block. */
    public AppointmentResponse toPatientView(Appointment appointment) {
        return toResponse(appointment, false, List.of(), null);
    }

    /** Appointment detail as the patient sees it with its reminder ids. */
    public AppointmentResponse toPatientView(Appointment appointment, List<Long> reminderIds) {
        return toPatientView(appointment, reminderIds, null);
    }

    /** Appointment detail as the patient sees it with reminders and the safe payment summary. */
    public AppointmentResponse toPatientView(Appointment appointment, List<Long> reminderIds,
                                             AppointmentPaymentSummaryResponse payment) {
        return toResponse(appointment, false,
                reminderIds == null ? List.of() : reminderIds, payment);
    }

    /** Appointment detail as the doctor sees it: includes the patient block. */
    public AppointmentResponse toDoctorView(Appointment appointment) {
        return toResponse(appointment, true, List.of(), null);
    }

    /** Appointment detail as the doctor sees it with its reminder ids. */
    public AppointmentResponse toDoctorView(Appointment appointment, List<Long> reminderIds) {
        return toDoctorView(appointment, reminderIds, null);
    }

    /** Appointment detail as the doctor sees it with reminders and the safe payment summary. */
    public AppointmentResponse toDoctorView(Appointment appointment, List<Long> reminderIds,
                                            AppointmentPaymentSummaryResponse payment) {
        return toResponse(appointment, true,
                reminderIds == null ? List.of() : reminderIds, payment);
    }

    /** Privacy-safe projection of a payment attached to an appointment. */
    public AppointmentPaymentSummaryResponse toPaymentSummary(Payment payment) {
        if (payment == null) {
            return null;
        }
        return new AppointmentPaymentSummaryResponse(payment.getStatus(), payment.getAmount(),
                payment.getCurrency(), payment.getPaidAt(), payment.getDoctorAllocationAmount(),
                payment.getHamyarCommissionAmount(), payment.getCommissionRate());
    }

    /** Compact appointment projection for lists and the daily schedule. */
    public AppointmentSummaryResponse toSummary(Appointment appointment, boolean includePatient) {
        return new AppointmentSummaryResponse(
                appointment.getId(),
                appointment.getStatus(),
                appointment.getSessionType(),
                doctorMapper.toSummary(appointment.getDoctor()),
                includePatient ? toPatientSummary(appointment.getPatient()) : null,
                appointment.getStartAt(),
                appointment.getEndAt(),
                appointment.getPriceAmount(),
                appointment.getPriceCurrency(),
                appointment.getPaymentExpiresAt());
    }

    /**
     * Side-effect-free booking preview.
     *
     * @param attendance             the attendance block computed from the resolved type
     * @param assessmentShared       whether the caller's assessment will be shared
     * @param reminderLeadTimeMinutes the patient's reminder lead time, resolved by the service
     * @param paymentTimeoutMinutes   minutes allowed to pay after booking
     */
    public AppointmentPreviewResponse toPreview(Doctor doctor, AvailabilitySlot slot,
                                                ConsultationType sessionType,
                                                AttendanceResponse attendance,
                                                boolean assessmentShared,
                                                int reminderLeadTimeMinutes,
                                                BigDecimal priceAmount, String priceCurrency,
                                                int paymentTimeoutMinutes) {
        return new AppointmentPreviewResponse(
                doctorMapper.toSummary(doctor),
                new SlotTimeResponse(slot.getId(), slot.getStartAt(), slot.getEndAt()),
                sessionType,
                attendance,
                assessmentShared,
                reminderLeadTimeMinutes,
                priceAmount,
                priceCurrency,
                paymentTimeoutMinutes);
    }

    /** Result of a successful booking, including the generated appointment reminder ids. */
    public BookAppointmentResponse toBookResponse(Appointment appointment,
                                                  List<Long> reminderIds) {
        return new BookAppointmentResponse(
                appointment.getId(),
                appointment.getStatus(),
                appointment.getSessionType(),
                doctorMapper.toSummary(appointment.getDoctor()),
                appointment.getStartAt(),
                appointment.getEndAt(),
                isAssessmentShared(appointment),
                appointment.getRescheduledFrom() == null
                        ? null : appointment.getRescheduledFrom().getId(),
                reminderIds,
                appointment.getPriceAmount(),
                appointment.getPriceCurrency(),
                appointment.getPaymentExpiresAt());
    }

    /**
     * Attendance details of one appointment.
     *
     * @param includeJoinUrl whether the caller is inside the availability window (NFR-04)
     * @param joinUrl        the slot's meeting URL, or null for in-person visits
     * @param meeting        the JaaS room and token, or null when JaaS is disabled
     */
    public SessionInfoResponse toSessionInfo(Appointment appointment, boolean includeJoinUrl,
                                             String joinUrl, SessionMeetingResponse meeting) {
        AvailabilitySlot slot = appointment.getSlot();
        return new SessionInfoResponse(
                appointment.getSessionType(),
                slot.getLocationAddress(),
                includeJoinUrl ? joinUrl : null,
                includeJoinUrl ? meeting : null,
                appointment.getStartAt(),
                appointment.getEndAt(),
                appointment.getStatus());
    }

    /** Assessment summary shared with the doctor; only callable when consent is recorded. */
    public SharedSummaryResponse toSharedSummary(AiAssessment assessment) {
        SuggestedSpecialtyResponse suggested = assessment.getRecommendedSpecialty() == null ? null
                : new SuggestedSpecialtyResponse(assessment.getRecommendedSpecialty().getId(),
                        assessment.getRecommendedSpecialty().getName());
        return new SharedSummaryResponse(
                assessment.getId(),
                assessment.getSymptomText(),
                suggested,
                assessment.isEmergency(),
                assessment.getCreatedAt());
    }

    /** Persisted booking proposal. */
    public BookingProposalResponse toProposalResponse(BookingProposal proposal) {
        return new BookingProposalResponse(
                proposal.getId(),
                proposal.getStatus(),
                proposal.getSpecialty() == null ? null : doctorMapper.toSpecialty(proposal.getSpecialty()),
                proposal.getDoctor() == null ? null : doctorMapper.toSummary(proposal.getDoctor()),
                proposal.getSlot() == null ? null
                        : new SlotTimeResponse(proposal.getSlot().getId(),
                                proposal.getSlot().getStartAt(), proposal.getSlot().getEndAt()),
                proposal.getSessionType(),
                proposal.getAssessment() == null ? null : proposal.getAssessment().getId(),
                proposal.getAppointment() == null ? null : proposal.getAppointment().getId(),
                proposal.getCreatedAt());
    }

    /**
     * Builds the booking of a slot. The composite foreign key requires the doctor, startAt and
     * endAt to equal the slot's values, so they are copied from the slot and never from the request
     * (ERD section 6). Sharing is only recorded when an assessment is actually linked.
     */
    public Appointment toNewAppointmentFromSlot(User patient, AvailabilitySlot slot,
                                                ConsultationType sessionType,
                                                AiAssessment assessment,
                                                boolean shareSummaryWithDoctor) {
        Appointment appointment = new Appointment(patient, slot.getDoctor(), slot,
                slot.getStartAt(), slot.getEndAt(), sessionType);
        appointment.setAssessment(assessment);
        appointment.setShareSummaryWithDoctor(shareSummaryWithDoctor && assessment != null);
        appointment.setStatus(AppointmentStatus.PENDING_PAYMENT);
        return appointment;
    }

    /**
     * Builds the replacement appointment of a reschedule (ERD D7): same patient, new slot, with the
     * assessment link and sharing flag inherited from the previous appointment.
     */
    public Appointment toRescheduledAppointment(Appointment previous, AvailabilitySlot slot,
                                                ConsultationType sessionType) {
        Appointment replacement = toNewAppointmentFromSlot(previous.getPatient(), slot, sessionType,
                previous.getAssessment(), previous.isShareSummaryWithDoctor());
        replacement.setReason(previous.getReason());
        replacement.setStatus(AppointmentStatus.CONFIRMED);
        replacement.setRescheduledFrom(previous);
        return replacement;
    }

    /** Builds a new empty booking proposal owned by the caller. */
    public BookingProposal toNewProposal(User user, String originalRequest) {
        BookingProposal proposal = new BookingProposal(user);
        proposal.setOriginalRequest(originalRequest);
        return proposal;
    }

    /** Pairs a speech-to-text transcript with the proposal it produced (API 3.6.1). */
    public VoiceBookingResponse toVoiceBooking(String transcript, BookingProposal proposal) {
        return new VoiceBookingResponse(transcript, toProposalResponse(proposal));
    }

    /**
     * Applies a proposal refinement. The service resolves the ids of the request into entities and
     * passes null for every value that must remain unchanged (API 3.6.3).
     */
    public void applyProposalUpdate(BookingProposal proposal, Doctor doctor, AvailabilitySlot slot,
                                    ConsultationType sessionType) {
        if (doctor != null) {
            proposal.setDoctor(doctor);
        }
        if (slot != null) {
            proposal.setSlot(slot);
        }
        if (sessionType != null) {
            proposal.setSessionType(sessionType);
        }
    }

    /** Records a cancellation with the canceller and the supplied instant. */
    public void applyCancellation(Appointment appointment, CancelAppointmentRequest request,
                                  User cancelledBy, Instant now) {
        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointment.setCancelledAt(now);
        appointment.setCancelledBy(cancelledBy);
        appointment.setCancellationReason(request.reason());
    }

    /** Replaces the assessment link and sharing flag after the ownership check. */
    public void applyShareSummary(Appointment appointment, AiAssessment assessment,
                                  Boolean shareSummaryWithDoctor) {
        appointment.setAssessment(assessment);
        appointment.setShareSummaryWithDoctor(Boolean.TRUE.equals(shareSummaryWithDoctor)
                && assessment != null);
    }

    /** Writes the doctor's link on the slot, where the meeting URL lives (ERD D5, API 3.5.10). */
    public void applySessionLink(AvailabilitySlot slot, SessionLinkRequest request) {
        slot.setMeetingUrl(request.joinUrl());
    }

    /** Builds a moderated review of a completed visit (ERD D18). */
    public DoctorReview toNewReview(CreateReviewRequest request, Doctor doctor, User patient,
                                    Appointment appointment) {
        DoctorReview review = new DoctorReview(doctor, patient, appointment,
                request.rating().shortValue());
        review.setComment(request.comment());
        return review;
    }

    /** Public review projection without patient identity. */
    public ReviewResponse toReviewResponse(DoctorReview review) {
        return new ReviewResponse(
                review.getId(),
                review.getRating(),
                review.getComment(),
                review.getModerationStatus(),
                review.getCreatedAt());
    }

    private AppointmentResponse toResponse(Appointment appointment, boolean includePatient,
                                           List<Long> reminderIds,
                                           AppointmentPaymentSummaryResponse payment) {
        User canceller = appointment.getCancelledBy();
        return new AppointmentResponse(
                appointment.getId(),
                appointment.getStatus(),
                doctorMapper.toSummary(appointment.getDoctor()),
                includePatient ? toPatientSummary(appointment.getPatient()) : null,
                appointment.getStartAt(),
                appointment.getEndAt(),
                appointment.getSessionType(),
                appointment.getReason(),
                isAssessmentShared(appointment),
                appointment.getRescheduledFrom() == null
                        ? null : appointment.getRescheduledFrom().getId(),
                appointment.getCancelledAt(),
                canceller == null ? null
                        : new PersonRefResponse(canceller.getId(), canceller.getFullName()),
                appointment.getCancellationReason(),
                appointment.getCreatedAt(),
                appointment.getUpdatedAt(),
                reminderIds,
                appointment.getPriceAmount(),
                appointment.getPriceCurrency(),
                appointment.getPaymentExpiresAt(),
                payment);
    }

    private static PatientSummaryResponse toPatientSummary(User patient) {
        return new PatientSummaryResponse(patient.getId(), patient.getFullName());
    }

    private static boolean isAssessmentShared(Appointment appointment) {
        return appointment.isShareSummaryWithDoctor() && appointment.getAssessment() != null;
    }
}

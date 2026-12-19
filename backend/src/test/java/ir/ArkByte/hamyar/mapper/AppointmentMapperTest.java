package ir.ArkByte.hamyar.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPaymentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceMethod;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.api.dto.CancelAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.CreateReviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.ReviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionInfoResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest;
import ir.ArkByte.hamyar.appointment.api.dto.SessionMeetingResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SharedSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.BookingProposal;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.DoctorReview;
import ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

class AppointmentMapperTest {

    private final AppointmentMapper mapper = new AppointmentMapper(new DoctorMapper());

    private final User patient = TestFixtures.user(42L, RoleName.PATIENT);
    private final User doctorUser = TestFixtures.user(12L, RoleName.DOCTOR);
    private final Specialty specialty = TestFixtures.specialty(4, "قلب و عروق");
    private final Doctor doctor = TestFixtures.doctor(12L, doctorUser, specialty);
    private final AvailabilitySlot slot = TestFixtures.slot(345L, doctor);
    private final AiAssessment assessment = TestFixtures.assessment(77L, patient, specialty);
    private final Appointment appointment = TestFixtures.appointment(501L, patient, doctor, slot,
            assessment);

    @Test
    void patientViewHidesThePatientBlock() {
        AppointmentResponse response = mapper.toPatientView(appointment);

        assertEquals(501L, response.id());
        assertEquals(AppointmentStatus.CONFIRMED, response.status());
        assertNotNull(response.doctor());
        assertNull(response.patient());
        assertEquals(slot.getStartAt(), response.startAt());
        assertEquals(slot.getEndAt(), response.endAt());
        assertEquals(true, response.assessmentShared());
        assertEquals(new BigDecimal("400000.00"), response.priceAmount());
        assertEquals("IRT", response.priceCurrency());
        assertNull(response.paymentExpiresAt());
        assertEquals(TestFixtures.CREATED, response.updatedAt());
        assertNull(response.payment());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void paymentSummaryExposesOnlySafeFields() {
        Payment payment = new Payment(patient, new BigDecimal("400000.00"), "نوبت", "MOCK");
        payment.approve(doctorUser, "gateway-ref", TestFixtures.NOW);

        AppointmentPaymentSummaryResponse summary = mapper.toPaymentSummary(payment);

        assertNotNull(summary);
        assertEquals(PaymentStatus.APPROVED, summary.status());
        assertEquals(0, new BigDecimal("400000.00").compareTo(summary.amount()));
        assertEquals("IRT", summary.currency());
        assertEquals(TestFixtures.NOW, summary.paidAt());
        assertEquals(4, AppointmentPaymentSummaryResponse.class.getRecordComponents().length);
        TestFixtures.assertNoForbiddenComponents(summary);
    }

    @Test
    void doctorViewIncludesThePatient() {
        AppointmentResponse response = mapper.toDoctorView(appointment);

        assertNotNull(response.patient());
        assertEquals(42L, response.patient().id());
        assertEquals("کاربر 42", response.patient().name());
    }

    @Test
    void summaryRespectsThePatientVisibilityFlag() {
        AppointmentSummaryResponse withoutPatient = mapper.toSummary(appointment, false);
        AppointmentSummaryResponse withPatient = mapper.toSummary(appointment, true);

        assertNull(withoutPatient.patient());
        assertNotNull(withPatient.patient());
        assertNotNull(withPatient.doctor());
        assertEquals(new BigDecimal("400000.00"), withPatient.priceAmount());
        assertEquals("IRT", withPatient.priceCurrency());
        assertNull(withPatient.paymentExpiresAt());
        TestFixtures.assertNoForbiddenComponents(withPatient);
    }

    @Test
    void previewCarriesTheSuppliedAttendanceBlock() {
        AttendanceResponse attendance = new AttendanceResponse(AttendanceMethod.VIDEO, null,
                TestFixtures.NOW.plusSeconds(900));

        AppointmentPreviewResponse response = mapper.toPreview(doctor, slot,
                ConsultationType.VIRTUAL, attendance, false, 60, new BigDecimal("400000"), "IRT", 15);

        assertNotNull(response.doctor());
        assertEquals(345L, response.slot().id());
        assertEquals(ConsultationType.VIRTUAL, response.sessionType());
        assertEquals(AttendanceMethod.VIDEO, response.attendance().method());
        assertEquals(false, response.assessmentShared());
        assertEquals(60, response.reminderLeadTimeMinutes());
        assertEquals(new BigDecimal("400000"), response.priceAmount());
        assertEquals("IRT", response.priceCurrency());
        assertEquals(15, response.paymentTimeoutMinutes());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void bookResponseCarriesReminderIds() {
        BookAppointmentResponse response = mapper.toBookResponse(appointment, List.of(61L, 62L));

        assertEquals(501L, response.id());
        assertEquals(AppointmentStatus.CONFIRMED, response.status());
        assertEquals(List.of(61L, 62L), response.reminderIds());
        assertTrue(response.assessmentShared());
        assertNull(response.rescheduledFromId());
        assertEquals(new BigDecimal("400000.00"), response.priceAmount());
        assertEquals("IRT", response.priceCurrency());
        assertNull(response.paymentExpiresAt());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void pendingPaymentExpiryIsMappedInViewsAndBookResponse() {
        Instant expiresAt = TestFixtures.NOW.plusSeconds(900);
        appointment.setStatus(AppointmentStatus.PENDING_PAYMENT);
        appointment.setPaymentExpiresAt(expiresAt);

        AppointmentResponse patientView = mapper.toPatientView(appointment);
        AppointmentSummaryResponse summary = mapper.toSummary(appointment, false);
        BookAppointmentResponse booked = mapper.toBookResponse(appointment, List.of());

        assertEquals(AppointmentStatus.PENDING_PAYMENT, patientView.status());
        assertEquals(expiresAt, patientView.paymentExpiresAt());
        assertEquals(expiresAt, summary.paymentExpiresAt());
        assertEquals(AppointmentStatus.PENDING_PAYMENT, booked.status());
        assertEquals(expiresAt, booked.paymentExpiresAt());
        assertEquals(List.of(), booked.reminderIds());
    }

    @Test
    void sessionInfoHidesTheJoinUrlOutsideTheWindow() {
        SessionMeetingResponse meeting = new SessionMeetingResponse("8x8.vc",
                "vpaas-magic-cookie-test", "hamyar-4f49", "signed-token",
                TestFixtures.NOW.plusSeconds(1800));
        SessionInfoResponse hidden = mapper.toSessionInfo(appointment, false,
                "https://8x8.vc/vpaas-magic-cookie-test/hamyar-4f49", meeting);
        SessionInfoResponse visible = mapper.toSessionInfo(appointment, true,
                "https://8x8.vc/vpaas-magic-cookie-test/hamyar-4f49", meeting);

        assertNull(hidden.joinUrl());
        assertNull(hidden.meeting());
        assertEquals("https://8x8.vc/vpaas-magic-cookie-test/hamyar-4f49", visible.joinUrl());
        assertEquals(meeting, visible.meeting());
        assertEquals(slot.getLocationAddress(), visible.locationAddress());
        TestFixtures.assertNoForbiddenComponents(visible);
    }

    @Test
    void sessionInfoCarriesNoMeetingWhenJaasIsDisabled() {
        SessionInfoResponse response = mapper.toSessionInfo(appointment, true,
                "https://meet.jit.si/hamyar-345", null);

        assertNull(response.meeting());
        assertEquals("https://meet.jit.si/hamyar-345", response.joinUrl());
    }

    @Test
    void sharedSummaryComesFromTheAssessment() {
        SharedSummaryResponse response = mapper.toSharedSummary(assessment);

        assertEquals(77L, response.assessmentId());
        assertEquals("درد قفسه سینه", response.symptomText());
        assertNotNull(response.suggestedSpecialty());
        assertTrue(response.isEmergency());
        assertNotNull(response.createdAt());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void proposalResponseIsFullyPopulated() {
        BookingProposal proposal = TestFixtures.proposal(9L, patient, specialty, doctor, slot,
                assessment);

        BookingProposalResponse response = mapper.toProposalResponse(proposal);

        assertEquals(9L, response.id());
        assertNotNull(response.specialty());
        assertNotNull(response.doctor());
        assertNotNull(response.slot());
        assertEquals(77L, response.assessmentId());
        assertNull(response.appointmentId());
        assertNotNull(response.createdAt());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void proposalWithOnlyItsOwnerDoesNotThrow() {
        BookingProposal proposal = new BookingProposal(patient);

        BookingProposalResponse response = mapper.toProposalResponse(proposal);

        assertNull(response.specialty());
        assertNull(response.doctor());
        assertNull(response.slot());
        assertNull(response.assessmentId());
        assertNull(response.appointmentId());
    }

    @Test
    void newAppointmentCopiesDoctorAndTimesFromTheSlot() {
        Appointment created = mapper.toNewAppointmentFromSlot(patient, slot, ConsultationType.VIRTUAL,
                assessment, true);

        assertSame(patient, created.getPatient());
        assertSame(slot.getDoctor(), created.getDoctor());
        assertEquals(slot.getStartAt(), created.getStartAt());
        assertEquals(slot.getEndAt(), created.getEndAt());
        assertEquals(ConsultationType.VIRTUAL, created.getSessionType());
        assertSame(assessment, created.getAssessment());
        assertTrue(created.isShareSummaryWithDoctor());
        assertEquals(AppointmentStatus.PENDING_PAYMENT, created.getStatus());
        assertNull(created.getPaymentExpiresAt());
    }

    @Test
    void sharingWithoutAnAssessmentIsNotRecorded() {
        Appointment created = mapper.toNewAppointmentFromSlot(patient, slot, ConsultationType.VIRTUAL,
                null, true);

        assertFalse(created.isShareSummaryWithDoctor());
        assertNull(created.getAssessment());
    }

    @Test
    void rescheduledAppointmentInheritsTheAssessmentAndTheOrigin() {
        AvailabilitySlot newSlot = TestFixtures.slot(346L, doctor);

        Appointment replacement = mapper.toRescheduledAppointment(appointment, newSlot,
                ConsultationType.VIRTUAL);

        appointment.setReason("درد زانو");
        Appointment replacementWithReason = mapper.toRescheduledAppointment(appointment, newSlot,
                ConsultationType.VIRTUAL);
        assertSame(appointment, replacementWithReason.getRescheduledFrom());
        assertEquals("درد زانو", replacementWithReason.getReason());

        assertSame(appointment, replacement.getRescheduledFrom());
        assertSame(assessment, replacement.getAssessment());
        assertTrue(replacement.isShareSummaryWithDoctor());
        assertEquals(newSlot.getStartAt(), replacement.getStartAt());
        assertSame(newSlot.getDoctor(), replacement.getDoctor());
        assertEquals(AppointmentStatus.CONFIRMED, replacement.getStatus());
        assertNull(replacement.getPaymentExpiresAt());
    }

    @Test
    void proposalCreationAndUpdate() {
        BookingProposal proposal = mapper.toNewProposal(patient, "یه نوبت قلبی می‌خوام");
        assertSame(patient, proposal.getUser());
        assertEquals("یه نوبت قلبی می‌خوام", proposal.getOriginalRequest());

        AvailabilitySlot newSlot = TestFixtures.slot(346L, doctor);
        mapper.applyProposalUpdate(proposal, null, null, null);
        assertNull(proposal.getDoctor());

        mapper.applyProposalUpdate(proposal, doctor, newSlot, ConsultationType.IN_PERSON);
        assertSame(doctor, proposal.getDoctor());
        assertSame(newSlot, proposal.getSlot());
        assertEquals(ConsultationType.IN_PERSON, proposal.getSessionType());
    }

    @Test
    void cancellationRecordsTheCancellerAndReason() {
        Instant cancelledAt = TestFixtures.NOW.plusSeconds(30);

        mapper.applyCancellation(appointment, new CancelAppointmentRequest("بیمار انصراف داد"),
                patient, cancelledAt);

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals(cancelledAt, appointment.getCancelledAt());
        assertSame(patient, appointment.getCancelledBy());
        assertEquals("بیمار انصراف داد", appointment.getCancellationReason());
    }

    @Test
    void sharingCanBeReplacedOrCleared() {
        mapper.applyShareSummary(appointment, null, Boolean.TRUE);
        assertNull(appointment.getAssessment());
        assertFalse(appointment.isShareSummaryWithDoctor());

        mapper.applyShareSummary(appointment, assessment, Boolean.TRUE);
        assertSame(assessment, appointment.getAssessment());
        assertTrue(appointment.isShareSummaryWithDoctor());
    }

    @Test
    void sessionLinkIsWrittenOnTheSlot() {
        mapper.applySessionLink(slot, new SessionLinkRequest("https://meet.jit.si/replacement"));

        assertEquals("https://meet.jit.si/replacement", slot.getMeetingUrl());
    }

    @Test
    void reviewMapsBothWays() {
        CreateReviewRequest request = new CreateReviewRequest(5, "خیلی خوب بود");

        DoctorReview review = mapper.toNewReview(request, doctor, patient, appointment);

        assertSame(doctor, review.getDoctor());
        assertSame(patient, review.getPatient());
        assertSame(appointment, review.getAppointment());
        assertEquals((short) 5, review.getRating());
        assertEquals("خیلی خوب بود", review.getComment());
        assertEquals(ReviewModerationStatus.PENDING, review.getModerationStatus());

        TestFixtures.setField(review, "id", 1L);
        ReviewResponse response = mapper.toReviewResponse(review);
        assertEquals(1L, response.id());
        assertEquals((short) 5, response.rating());
        assertEquals(ReviewModerationStatus.PENDING, response.moderationStatus());
        assertNotNull(response.comment());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void voiceBookingPairsTheTranscriptWithTheProposal() {
        BookingProposal proposal = TestFixtures.proposal(9L, patient, specialty, doctor, slot,
                assessment);

        var response = mapper.toVoiceBooking("یه نوبت قلبی می‌خوام", proposal);

        assertEquals("یه نوبت قلبی می‌خوام", response.transcript());
        assertEquals(9L, response.proposal().id());
    }

    @Test
    void mapperHoldsNoPersistenceInfrastructure() {
        TestFixtures.assertNoPersistenceFields(AppointmentMapper.class);
    }
}

package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.api.dto.FallbackLinkResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.video.config.FallbackLinkProperties;
import ir.ArkByte.hamyar.video.service.FallbackLinkService;
import ir.ArkByte.hamyar.video.service.GoogleMeetUrlValidator;

/** Authorization, expiry and first-write-wins behavior of the shared fallback link. */
@ExtendWith(MockitoExtension.class)
class FallbackLinkServiceTest {

    private static final long PATIENT_ID = 42L;
    private static final long DOCTOR_USER_ID = 12L;
    private static final long STRANGER_ID = 77L;
    private static final long APPOINTMENT_ID = 501L;
    private static final Instant NOW = TestFixtures.NOW;
    private static final String URL = "https://meet.google.com/abc-defg-hij";
    private static final String OTHER_URL = "https://meet.google.com/xyz-uvwx-rst";

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private VirtualSessionRepository virtualSessionRepository;

    private FallbackLinkProperties properties;
    private FallbackLinkService service;
    private User patient;
    private Doctor doctor;
    private AvailabilitySlot slot;
    private Appointment appointment;
    private Instant endAt;

    @BeforeEach
    void setUp() {
        properties = new FallbackLinkProperties();
        service = new FallbackLinkService(appointmentRepository, virtualSessionRepository,
                properties, Clock.fixed(NOW, ZoneOffset.UTC), new GoogleMeetUrlValidator());

        patient = TestFixtures.user(PATIENT_ID, RoleName.PATIENT);
        doctor = TestFixtures.doctor(12L, TestFixtures.user(DOCTOR_USER_ID, RoleName.DOCTOR),
                TestFixtures.specialty(4, "قلب و عروق"));
        slot = TestFixtures.slot(345L, doctor);
        appointment = TestFixtures.appointment(APPOINTMENT_ID, patient, doctor, slot, null);
        endAt = appointment.getEndAt();
    }

    private void stubParty(long userId) {
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, userId))
                .thenReturn(Optional.of(appointment));
    }

    private void stubDoctorLock() {
        when(appointmentRepository.findByIdAndDoctorUserIdForUpdate(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));
    }

    private FallbackLinkService serviceAt(Instant instant) {
        return new FallbackLinkService(appointmentRepository, virtualSessionRepository,
                properties, Clock.fixed(instant, ZoneOffset.UTC), new GoogleMeetUrlValidator());
    }

    private VirtualSession session(String url, Instant expiresAt) {
        VirtualSession session = new VirtualSession(appointment);
        session.setFallbackLinkUrl(url);
        session.setFallbackLinkExpiresAt(expiresAt);
        return session;
    }

    private void stubRetrievalSession(VirtualSession session) {
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.ofNullable(session));
    }

    private void stubSubmissionSession(VirtualSession session) {
        when(virtualSessionRepository.findByAppointmentIdForUpdate(APPOINTMENT_ID))
                .thenReturn(Optional.ofNullable(session));
    }

    // ---------------------------------------------------------------------------------------------
    // retrieval
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the doctor and the patient receive the identical persisted link and expiration")
    void doctorAndPatientReceiveTheSameLink() {
        Instant expiresAt = endAt.plus(Duration.ofMinutes(10));
        stubParty(DOCTOR_USER_ID);
        stubParty(PATIENT_ID);
        stubRetrievalSession(session(URL, expiresAt));

        FallbackLinkResponse doctorResponse =
                service.getFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID);
        FallbackLinkResponse patientResponse =
                service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID);

        assertEquals(new FallbackLinkResponse(APPOINTMENT_ID, URL, expiresAt), doctorResponse);
        assertEquals(doctorResponse, patientResponse);
        assertEquals(APPOINTMENT_ID, doctorResponse.appointmentId());
    }

    @Test
    @DisplayName("an unrelated user and an unknown appointment both answer 404 RES-001")
    void unrelatedUserAndUnknownAppointmentAreNotFound() {
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, STRANGER_ID))
                .thenReturn(Optional.empty());
        when(appointmentRepository.findByIdForParty(999L, PATIENT_ID))
                .thenReturn(Optional.empty());

        assertNotFound(() -> service.getFallbackLink(APPOINTMENT_ID, STRANGER_ID));
        assertNotFound(() -> service.getFallbackLink(999L, PATIENT_ID));
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("an in-person appointment is rejected with 422 BIZ-010")
    void inPersonAppointmentRejected() {
        appointment.setSessionType(ConsultationType.IN_PERSON);
        stubParty(PATIENT_ID);

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
        assertEquals(422, exception.getStatus().value());
        assertEquals("BIZ-010", exception.getCode());
    }

    @Test
    @DisplayName("a cancelled appointment never returns a stored link")
    void cancelledAppointmentRejected() {
        appointment.setStatus(AppointmentStatus.CANCELLED);
        stubParty(PATIENT_ID);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
        assertEquals(409, exception.getStatus().value());
        assertEquals("BIZ-004", exception.getCode());
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("payment-pending and expired appointments are rejected on retrieval")
    void paymentPendingAndExpiredAppointmentsRejected() {
        stubParty(PATIENT_ID);
        appointment.setStatus(AppointmentStatus.PENDING_PAYMENT);
        assertThrows(ConflictException.class,
                () -> service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID));

        appointment.setStatus(AppointmentStatus.EXPIRED);
        assertThrows(ConflictException.class,
                () -> service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
    }

    @Test
    @DisplayName("a completed appointment can still return its unexpired link")
    void completedAppointmentRetrievalAllowedBeforeExpiry() {
        Instant expiresAt = endAt.plus(Duration.ofMinutes(10));
        appointment.setStatus(AppointmentStatus.COMPLETED);
        stubParty(PATIENT_ID);
        stubRetrievalSession(session(URL, expiresAt));

        FallbackLinkResponse response = service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID);

        assertEquals(URL, response.url());
        assertEquals(expiresAt, response.expiresAt());
    }

    @Test
    @DisplayName("the link can be read before the appointment starts")
    void beforeStartRetrievalAllowed() {
        Instant expiresAt = endAt.plus(Duration.ofMinutes(10));
        // TestFixtures places the slot one day after NOW.
        stubParty(DOCTOR_USER_ID);
        stubRetrievalSession(session(URL, expiresAt));

        FallbackLinkResponse response = service.getFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID);

        assertEquals(URL, response.url());
    }

    @Test
    @DisplayName("a missing virtual session answers 404 RES-001")
    void missingSessionIsNotFound() {
        stubParty(PATIENT_ID);
        stubRetrievalSession(null);

        assertNotFound(() -> service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
    }

    @Test
    @DisplayName("a session without fallback fields answers 404 RES-001")
    void missingFallbackFieldsAreNotFound() {
        stubParty(PATIENT_ID);
        stubRetrievalSession(session(null, null));

        assertNotFound(() -> service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
    }

    @Test
    @DisplayName("before the boundary the link is returned, at and after it the link is 422 BIZ-010")
    void expiryBoundary() {
        stubParty(PATIENT_ID);

        stubRetrievalSession(session(URL, NOW.plusSeconds(1)));
        assertEquals(URL, service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID).url());

        stubRetrievalSession(session(URL, NOW));
        BusinessRuleViolationException atBoundary = assertThrows(BusinessRuleViolationException.class,
                () -> service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
        assertEquals(422, atBoundary.getStatus().value());
        assertEquals("BIZ-010", atBoundary.getCode());

        stubRetrievalSession(session(URL, NOW.minusSeconds(1)));
        BusinessRuleViolationException afterBoundary = assertThrows(BusinessRuleViolationException.class,
                () -> service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
        assertEquals("BIZ-010", afterBoundary.getCode());
    }

    @Test
    @DisplayName("an inconsistent URL/expiration pair fails safely on retrieval without echoing the URL")
    void inconsistentPairFailsSafelyOnRetrieval() {
        stubParty(PATIENT_ID);
        stubRetrievalSession(session(URL, null));
        IllegalStateException noExpiry = assertThrows(IllegalStateException.class,
                () -> service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
        assertFalse(noExpiry.getMessage().contains(URL));

        stubRetrievalSession(session(null, NOW.plusSeconds(60)));
        assertThrows(IllegalStateException.class,
                () -> service.getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
    }

    // ---------------------------------------------------------------------------------------------
    // submission
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the first submission stores the URL and endAt plus the default ten-minute margin")
    void firstSubmissionStoresUrlAndDefaultExpiration() {
        VirtualSession session = session(null, null);
        stubDoctorLock();
        stubSubmissionSession(session);

        FallbackLinkResponse response =
                service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL);

        Instant expectedExpiry = endAt.plus(Duration.ofMinutes(10));
        assertEquals(new FallbackLinkResponse(APPOINTMENT_ID, URL, expectedExpiry), response);
        assertEquals(URL, session.getFallbackLinkUrl());
        assertEquals(expectedExpiry, session.getFallbackLinkExpiresAt());
        verify(virtualSessionRepository).save(session);
    }

    @Test
    @DisplayName("a custom expiration margin is used instead of the default")
    void customExpirationMarginUsed() {
        properties.setExpirationMargin(Duration.ofMinutes(25));
        VirtualSession session = session(null, null);
        stubDoctorLock();
        stubSubmissionSession(session);

        FallbackLinkResponse response =
                service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL);

        assertEquals(endAt.plus(Duration.ofMinutes(25)), response.expiresAt());
        assertEquals(endAt.plus(Duration.ofMinutes(25)), session.getFallbackLinkExpiresAt());
    }

    @Test
    @DisplayName("the submitted URL is stored exactly as entered, including host case")
    void submittedUrlStoredUnchanged() {
        String mixedCase = "https://Meet.Google.Com/abc-defg-hij";
        VirtualSession session = session(null, null);
        stubDoctorLock();
        stubSubmissionSession(session);

        FallbackLinkResponse response =
                service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, mixedCase);

        assertEquals(mixedCase, response.url());
        assertEquals(mixedCase, session.getFallbackLinkUrl());
    }

    @Test
    @DisplayName("an unknown or foreign appointment answers 404 RES-001 on submission")
    void foreignAppointmentSubmissionIsNotFound() {
        when(appointmentRepository.findByIdAndDoctorUserIdForUpdate(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.empty());

        assertNotFound(() -> service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL));
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("a completed appointment rejects new submissions with 409 BIZ-004")
    void completedAppointmentSubmissionRejected() {
        appointment.setStatus(AppointmentStatus.COMPLETED);
        stubDoctorLock();

        ConflictException exception = assertThrows(ConflictException.class,
                () -> service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL));
        assertEquals(409, exception.getStatus().value());
        assertEquals("BIZ-004", exception.getCode());
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("a cancelled appointment rejects new submissions with 409 BIZ-004")
    void cancelledAppointmentSubmissionRejected() {
        appointment.setStatus(AppointmentStatus.CANCELLED);
        stubDoctorLock();

        assertThrows(ConflictException.class,
                () -> service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL));
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("an in-person appointment rejects submission with 422 BIZ-010")
    void inPersonSubmissionRejected() {
        appointment.setSessionType(ConsultationType.IN_PERSON);
        stubDoctorLock();

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL));
        assertEquals("BIZ-010", exception.getCode());
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("a missing virtual session is rejected and never created automatically")
    void missingSessionSubmissionRejectedWithoutCreation() {
        stubDoctorLock();
        stubSubmissionSession(null);

        assertNotFound(() -> service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL));
        verify(virtualSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("submitting the exact same URL while unexpired is idempotent and keeps the stored expiry")
    void sameUrlResubmissionIsIdempotent() {
        properties.setExpirationMargin(Duration.ofMinutes(30));
        Instant originalExpiry = endAt.plus(Duration.ofMinutes(10));
        VirtualSession session = session(URL, originalExpiry);
        stubDoctorLock();
        stubSubmissionSession(session);

        FallbackLinkResponse response =
                service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL);

        assertEquals(new FallbackLinkResponse(APPOINTMENT_ID, URL, originalExpiry), response);
        assertEquals(URL, session.getFallbackLinkUrl());
        assertEquals(originalExpiry, session.getFallbackLinkExpiresAt());
        verify(virtualSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("a different URL while the stored link is valid is rejected with 409 BIZ-004")
    void differentUnexpiredUrlRejected() {
        Instant originalExpiry = endAt.plus(Duration.ofMinutes(10));
        VirtualSession session = session(URL, originalExpiry);
        stubDoctorLock();
        stubSubmissionSession(session);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, OTHER_URL));
        assertEquals(409, exception.getStatus().value());
        assertEquals("BIZ-004", exception.getCode());
        assertEquals(URL, session.getFallbackLinkUrl());
        assertEquals(originalExpiry, session.getFallbackLinkExpiresAt());
        verify(virtualSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("an expired link can be replaced and the expiration is recalculated")
    void expiredUrlCanBeReplacedWithRecalculatedExpiry() {
        properties.setExpirationMargin(Duration.ofMinutes(20));
        VirtualSession session = session(URL, NOW.minusSeconds(60));
        stubDoctorLock();
        stubSubmissionSession(session);

        FallbackLinkResponse response =
                service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, OTHER_URL);

        Instant expectedExpiry = endAt.plus(Duration.ofMinutes(20));
        assertEquals(new FallbackLinkResponse(APPOINTMENT_ID, OTHER_URL, expectedExpiry), response);
        assertEquals(OTHER_URL, session.getFallbackLinkUrl());
        assertEquals(expectedExpiry, session.getFallbackLinkExpiresAt());
        verify(virtualSessionRepository).save(session);
    }

    @Test
    @DisplayName("an expired link is replaceable at the exact expiry boundary too")
    void expiredAtBoundaryCanBeReplaced() {
        VirtualSession session = session(URL, NOW);
        stubDoctorLock();
        stubSubmissionSession(session);

        FallbackLinkResponse response =
                service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, OTHER_URL);

        assertEquals(OTHER_URL, response.url());
        assertEquals(endAt.plus(Duration.ofMinutes(10)), response.expiresAt());
    }

    @Test
    @DisplayName("an invalid URL is 422 VAL-010 and never echoed in the error")
    void invalidUrlRejectedWithoutEcho() {
        VirtualSession session = session(null, null);
        stubDoctorLock();
        stubSubmissionSession(session);
        String invalid = "https://meet.google.com.evil.example/secret-token";

        FieldValidationException exception = assertThrows(FieldValidationException.class,
                () -> service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, invalid));

        assertEquals(422, exception.getStatus().value());
        assertEquals("VAL-010", exception.getCode());
        assertEquals("url", exception.getFieldErrors().getFirst().field());
        assertFalse(exception.getMessage().contains(invalid));
        assertFalse(exception.getFieldErrors().getFirst().message().contains("secret-token"));
        assertNull(session.getFallbackLinkUrl());
        verify(virtualSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("an inconsistent pair fails safely on submission without modifying it")
    void inconsistentPairFailsSafelyOnSubmission() {
        VirtualSession session = session(URL, null);
        stubDoctorLock();
        stubSubmissionSession(session);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, OTHER_URL));

        assertFalse(exception.getMessage().contains(URL));
        assertNull(session.getFallbackLinkExpiresAt());
        assertEquals(URL, session.getFallbackLinkUrl());
        verify(virtualSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("the service has no JaaS dependency and uses no JaaS property")
    void noJaasDependency() throws Exception {
        for (Field field : FallbackLinkService.class.getDeclaredFields()) {
            assertFalse(field.getType().getName().contains(".jaas")
                            || field.getType().getSimpleName().contains("Jaas"),
                    "unexpected JaaS dependency: " + field.getType().getName());
        }
        for (Constructor<?> constructor : FallbackLinkService.class.getConstructors()) {
            for (Class<?> parameter : constructor.getParameterTypes()) {
                assertFalse(parameter.getName().contains(".jaas")
                                || parameter.getSimpleName().contains("Jaas"),
                        "unexpected JaaS constructor parameter: " + parameter.getName());
            }
        }
    }

    @Test
    @DisplayName("non-expired submissions work for PENDING and CONFIRMED appointments")
    void pendingAndConfirmedSubmissionsAllowed() {
        stubDoctorLock();
        VirtualSession pendingSession = session(null, null);
        stubSubmissionSession(pendingSession);
        appointment.setStatus(AppointmentStatus.PENDING);
        assertEquals(URL, service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL).url());

        appointment.setStatus(AppointmentStatus.CONFIRMED);
        VirtualSession confirmedSession = session(null, null);
        stubSubmissionSession(confirmedSession);
        assertEquals(URL, service.submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL).url());
    }

    // ---------------------------------------------------------------------------------------------
    // submission deadline
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("an initial submission just before endAt is accepted")
    void initialSubmissionJustBeforeEndAtAccepted() {
        VirtualSession session = session(null, null);
        stubDoctorLock();
        stubSubmissionSession(session);

        FallbackLinkResponse response = serviceAt(endAt.minusSeconds(1))
                .submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL);

        assertEquals(new FallbackLinkResponse(
                APPOINTMENT_ID, URL, endAt.plus(Duration.ofMinutes(10))), response);
        assertEquals(URL, session.getFallbackLinkUrl());
        verify(virtualSessionRepository).save(session);
    }

    @Test
    @DisplayName("an initial submission exactly at endAt is rejected with 422 BIZ-010")
    void initialSubmissionAtEndAtRejected() {
        stubDoctorLock();

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> serviceAt(endAt).submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL));

        assertEquals(422, exception.getStatus().value());
        assertEquals("BIZ-010", exception.getCode());
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("an initial submission after endAt is rejected for PENDING and CONFIRMED")
    void initialSubmissionAfterEndAtRejected() {
        stubDoctorLock();
        for (AppointmentStatus status : new AppointmentStatus[] {
                AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED}) {
            appointment.setStatus(status);
            BusinessRuleViolationException exception =
                    assertThrows(BusinessRuleViolationException.class,
                            () -> serviceAt(endAt.plusSeconds(1))
                                    .submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL));
            assertEquals("BIZ-010", exception.getCode());
        }
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("replacing an expired link just before endAt is permitted")
    void expiredLinkReplacementJustBeforeEndAtAllowed() {
        properties.setExpirationMargin(Duration.ofMinutes(15));
        VirtualSession session = session(URL, endAt.minusSeconds(60));
        stubDoctorLock();
        stubSubmissionSession(session);

        FallbackLinkResponse response = serviceAt(endAt.minusSeconds(1))
                .submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, OTHER_URL);

        Instant expectedExpiry = endAt.plus(Duration.ofMinutes(15));
        assertEquals(new FallbackLinkResponse(APPOINTMENT_ID, OTHER_URL, expectedExpiry), response);
        assertEquals(OTHER_URL, session.getFallbackLinkUrl());
        assertEquals(expectedExpiry, session.getFallbackLinkExpiresAt());
        verify(virtualSessionRepository).save(session);
    }

    @Test
    @DisplayName("replacing an expired link exactly at endAt is rejected with 422 BIZ-010")
    void expiredLinkReplacementAtEndAtRejected() {
        VirtualSession session = session(URL, endAt.minusSeconds(60));
        stubDoctorLock();

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> serviceAt(endAt)
                        .submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, OTHER_URL));

        assertEquals(422, exception.getStatus().value());
        assertEquals("BIZ-010", exception.getCode());
        assertEquals(URL, session.getFallbackLinkUrl());
        assertEquals(endAt.minusSeconds(60), session.getFallbackLinkExpiresAt());
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("replacing an expired link after endAt is rejected with 422 BIZ-010")
    void expiredLinkReplacementAfterEndAtRejected() {
        VirtualSession session = session(URL, endAt.minusSeconds(60));
        stubDoctorLock();

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> serviceAt(endAt.plusSeconds(1))
                        .submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, OTHER_URL));

        assertEquals("BIZ-010", exception.getCode());
        assertEquals(URL, session.getFallbackLinkUrl());
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("same-URL resubmission just before endAt stays idempotent and keeps the stored expiry")
    void sameUrlResubmissionJustBeforeDeadlineIdempotent() {
        Instant storedExpiry = endAt.plus(Duration.ofMinutes(10));
        VirtualSession session = session(URL, storedExpiry);
        stubDoctorLock();
        stubSubmissionSession(session);

        FallbackLinkResponse response = serviceAt(endAt.minusSeconds(1))
                .submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL);

        assertEquals(new FallbackLinkResponse(APPOINTMENT_ID, URL, storedExpiry), response);
        verify(virtualSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("same-URL resubmission at endAt is rejected with 422 BIZ-010")
    void sameUrlResubmissionAtEndAtRejected() {
        VirtualSession session = session(URL, endAt.plus(Duration.ofMinutes(10)));
        stubDoctorLock();

        assertThrows(BusinessRuleViolationException.class,
                () -> serviceAt(endAt).submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, URL));
        verifyNoInteractions(virtualSessionRepository);
    }

    @Test
    @DisplayName("a different unexpired URL just before endAt is still 409 BIZ-004")
    void differentUnexpiredUrlJustBeforeDeadlineRejected() {
        Instant storedExpiry = endAt.plus(Duration.ofMinutes(10));
        VirtualSession session = session(URL, storedExpiry);
        stubDoctorLock();
        stubSubmissionSession(session);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> serviceAt(endAt.minusSeconds(1))
                        .submitFallbackLink(APPOINTMENT_ID, DOCTOR_USER_ID, OTHER_URL));

        assertEquals(409, exception.getStatus().value());
        assertEquals("BIZ-004", exception.getCode());
        assertEquals(URL, session.getFallbackLinkUrl());
        verify(virtualSessionRepository, never()).save(any());
    }

    // ---------------------------------------------------------------------------------------------
    // retrieval is independent of the submission deadline
    // ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("retrieval after endAt is allowed while the link is unexpired")
    void retrievalAfterEndAtAllowedBeforeExpiry() {
        Instant expiresAt = endAt.plus(Duration.ofMinutes(10));
        stubParty(PATIENT_ID);
        stubRetrievalSession(session(URL, expiresAt));

        FallbackLinkResponse confirmed = serviceAt(endAt.plusSeconds(60))
                .getFallbackLink(APPOINTMENT_ID, PATIENT_ID);
        assertEquals(new FallbackLinkResponse(APPOINTMENT_ID, URL, expiresAt), confirmed);

        appointment.setStatus(AppointmentStatus.COMPLETED);
        FallbackLinkResponse completed = serviceAt(endAt.plusSeconds(60))
                .getFallbackLink(APPOINTMENT_ID, PATIENT_ID);
        assertEquals(new FallbackLinkResponse(APPOINTMENT_ID, URL, expiresAt), completed);
    }

    @Test
    @DisplayName("retrieval after endAt is rejected at and after expiresAt with 422 BIZ-010")
    void retrievalAfterEndAtAtOrAfterExpiryRejected() {
        Instant expiresAt = endAt.plus(Duration.ofMinutes(10));
        stubParty(PATIENT_ID);
        stubRetrievalSession(session(URL, expiresAt));

        BusinessRuleViolationException atBoundary =
                assertThrows(BusinessRuleViolationException.class,
                        () -> serviceAt(expiresAt).getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
        assertEquals("BIZ-010", atBoundary.getCode());

        BusinessRuleViolationException afterBoundary =
                assertThrows(BusinessRuleViolationException.class,
                        () -> serviceAt(expiresAt.plusSeconds(1))
                                .getFallbackLink(APPOINTMENT_ID, PATIENT_ID));
        assertEquals("BIZ-010", afterBoundary.getCode());
    }

    private static void assertNotFound(org.junit.jupiter.api.function.Executable executable) {
        ResourceNotFoundException exception =
                assertThrows(ResourceNotFoundException.class, executable);
        assertEquals(404, exception.getStatus().value());
        assertEquals("RES-001", exception.getCode());
    }
}

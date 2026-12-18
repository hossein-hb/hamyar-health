package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import ir.ArkByte.hamyar.appointment.api.dto.PrescriptionDocumentResponse;
import ir.ArkByte.hamyar.appointment.config.PrescriptionDocumentProperties;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.DocumentAccessAction;
import ir.ArkByte.hamyar.appointment.domain.PrescriptionDocument;
import ir.ArkByte.hamyar.appointment.domain.PrescriptionDocumentAccessLog;
import ir.ArkByte.hamyar.appointment.mapper.PrescriptionDocumentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.PrescriptionDocumentAccessLogRepository;
import ir.ArkByte.hamyar.appointment.repository.PrescriptionDocumentRepository;
import ir.ArkByte.hamyar.appointment.service.DocumentFileValidator;
import ir.ArkByte.hamyar.appointment.service.MedicalDocumentStorage;
import ir.ArkByte.hamyar.appointment.service.PrescriptionDocumentService;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.PayloadTooLargeException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.exception.UnsupportedMediaTypeException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

/** Authorization, validation, storage and access-log rules of prescription documents. */
@ExtendWith(MockitoExtension.class)
class PrescriptionDocumentServiceTest {

    private static final long PATIENT_ID = 10L;
    private static final long OTHER_PATIENT_ID = 11L;
    private static final long DOCTOR_USER_ID = 20L;
    private static final long OTHER_DOCTOR_USER_ID = 21L;
    private static final long APPOINTMENT_ID = 501L;
    private static final long DOCUMENT_ID = 87L;
    private static final Instant NOW = TestFixtures.NOW;
    private static final byte[] PDF = """
            %PDF-1.4
            1 0 obj
            << /Type /Catalog >>
            endobj
            xref
            0 1
            trailer
            << /Size 1 >>
            startxref
            0
            %%EOF
            """.getBytes(StandardCharsets.US_ASCII);

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private PrescriptionDocumentRepository documentRepository;
    @Mock private PrescriptionDocumentAccessLogRepository accessLogRepository;
    @Mock private MedicalDocumentStorage storage;
    @Mock private AuditService auditService;

    private PrescriptionDocumentService service;
    private User patient;
    private User doctorUser;
    private Doctor doctor;
    private Appointment appointment;
    private PrescriptionDocument document;

    @BeforeEach
    void setUp() {
        service = new PrescriptionDocumentService(appointmentRepository, documentRepository,
                accessLogRepository, storage, new PrescriptionDocumentMapper(), auditService,
                new PrescriptionDocumentProperties(), Clock.fixed(NOW, ZoneOffset.UTC),
                new DocumentFileValidator());

        patient = TestFixtures.user(PATIENT_ID, RoleName.PATIENT);
        doctorUser = TestFixtures.user(DOCTOR_USER_ID, RoleName.DOCTOR);
        Specialty specialty = TestFixtures.specialty(3, "Cardiology");
        doctor = TestFixtures.doctor(20L, doctorUser, specialty);
        appointment = TestFixtures.appointment(APPOINTMENT_ID, patient, doctor,
                TestFixtures.slot(5L, doctor), null);
        appointment.setStartAt(NOW.minusSeconds(86_400));
        appointment.setEndAt(NOW.minusSeconds(86_400 - 1800));
        appointment.setStatus(AppointmentStatus.COMPLETED);
        appointment.setSessionType(ConsultationType.VIRTUAL);

        document = new PrescriptionDocument(appointment, doctorUser, "prescription.pdf",
                "appointments/501/key-1", "application/pdf", PDF.length);
        TestFixtures.setField(document, "id", DOCUMENT_ID);
        TestFixtures.setField(document, "uploadedAt", NOW);
        lenient().when(documentRepository.saveAndFlush(any(PrescriptionDocument.class)))
                .thenAnswer(call -> {
                    PrescriptionDocument saved = call.getArgument(0);
                    TestFixtures.setField(saved, "id", DOCUMENT_ID);
                    TestFixtures.setField(saved, "uploadedAt", NOW);
                    return saved;
                });
    }

    private static byte[] imageBytes(String format) {
        try {
            BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!ImageIO.write(image, format, output)) {
                throw new IllegalStateException("no ImageIO writer for " + format);
            }
            return output.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private MockMultipartFile pdfFile(String name) {
        return new MockMultipartFile("file", name, "application/pdf", PDF);
    }

    private void ownedAppointment() {
        when(appointmentRepository.findByIdAndDoctorUserIdForUpdate(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));
    }

    private void verifyNothingStored() {
        verifyNoInteractions(storage, auditService, accessLogRepository);
        verify(documentRepository, never()).saveAndFlush(any(PrescriptionDocument.class));
    }

    @Test
    @DisplayName("assigned doctor uploads a valid PDF to a completed appointment")
    void doctorUploadsValidPdfToCompletedAppointment() {
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1");

        PrescriptionDocumentResponse response = service.upload(DOCTOR_USER_ID,
                APPOINTMENT_ID, pdfFile("prescription.pdf"));

        assertEquals(DOCUMENT_ID, response.id());
        assertEquals(APPOINTMENT_ID, response.appointmentId());
        assertEquals("prescription.pdf", response.fileName());
        assertEquals("application/pdf", response.mimeType());
        assertEquals((long) PDF.length, response.fileSize());
        assertEquals(NOW, response.uploadedAt());

        ArgumentCaptor<byte[]> storedBytes = ArgumentCaptor.forClass(byte[].class);
        verify(storage).store(eq(APPOINTMENT_ID), storedBytes.capture());
        assertArrayEquals(PDF, storedBytes.getValue());

        ArgumentCaptor<PrescriptionDocument> saved =
                ArgumentCaptor.forClass(PrescriptionDocument.class);
        verify(documentRepository).saveAndFlush(saved.capture());
        assertEquals(DOCTOR_USER_ID, saved.getValue().getUploadedBy().getId());
        assertEquals(APPOINTMENT_ID, saved.getValue().getAppointment().getId());
        assertEquals("appointments/501/key-1", saved.getValue().getStorageKey());
        assertFalse(saved.getValue().getStorageKey().contains("prescription.pdf"));
        assertFalse(saved.getValue().getStorageKey().contains(".."));

        InOrder order = inOrder(auditService, documentRepository);
        order.verify(auditService).recordActor(DOCTOR_USER_ID);
        order.verify(documentRepository).saveAndFlush(any(PrescriptionDocument.class));
    }

    @Test
    @DisplayName("completed in-person appointments accept PNG and JPEG prescription files")
    void acceptsPngAndJpegForInPersonCompletedAppointment() {
        appointment.setSessionType(ConsultationType.IN_PERSON);
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1", "appointments/501/key-2");

        PrescriptionDocumentResponse png = service.upload(DOCTOR_USER_ID, APPOINTMENT_ID,
                new MockMultipartFile("file", "prescription.png", "image/png", imageBytes("png")));
        PrescriptionDocumentResponse jpeg = service.upload(DOCTOR_USER_ID, APPOINTMENT_ID,
                new MockMultipartFile("file", "prescription.jpg", "image/jpeg; charset=binary",
                        imageBytes("jpg")));

        assertEquals("image/png", png.mimeType());
        assertEquals("image/jpeg", jpeg.mimeType());
    }

    @Test
    @DisplayName("another doctor, a patient or an unrelated user cannot upload")
    void nonAssignedUsersCannotUpload() {
        when(appointmentRepository.findByIdAndDoctorUserIdForUpdate(APPOINTMENT_ID, OTHER_DOCTOR_USER_ID))
                .thenReturn(Optional.empty());
        when(appointmentRepository.findByIdAndDoctorUserIdForUpdate(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.empty());
        when(appointmentRepository.findByIdAndDoctorUserIdForUpdate(APPOINTMENT_ID, OTHER_PATIENT_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.upload(OTHER_DOCTOR_USER_ID, APPOINTMENT_ID, pdfFile("test.pdf")));
        assertThrows(ResourceNotFoundException.class,
                () -> service.upload(PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf")));
        assertThrows(ResourceNotFoundException.class,
                () -> service.upload(OTHER_PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf")));

        verifyNothingStored();
    }

    @Test
    @DisplayName("every non-completed appointment status rejects upload")
    void nonCompletedStatusesRejectUpload() {
        for (AppointmentStatus status : List.of(AppointmentStatus.PENDING,
                AppointmentStatus.PENDING_PAYMENT, AppointmentStatus.CONFIRMED,
                AppointmentStatus.CANCELLED, AppointmentStatus.EXPIRED)) {
            appointment.setStatus(status);
            ownedAppointment();
            assertThrows(ConflictException.class,
                    () -> service.upload(DOCTOR_USER_ID, APPOINTMENT_ID, pdfFile("test.pdf")),
                    "expected rejection for status: " + status);
        }

        verifyNothingStored();
    }

    @Test
    @DisplayName("the per-appointment quota blocks further prescription uploads")
    void quotaIsEnforced() {
        ownedAppointment();
        when(documentRepository.countByAppointmentId(APPOINTMENT_ID)).thenReturn(10L);

        assertThrows(BusinessRuleViolationException.class,
                () -> service.upload(DOCTOR_USER_ID, APPOINTMENT_ID, pdfFile("test.pdf")));

        verifyNothingStored();
    }

    @Test
    @DisplayName("empty, oversized, unsupported, disguised and unsafe files are rejected before the lock")
    void rejectsInvalidFilesBeforeLock() {
        assertThrows(FieldValidationException.class, () -> service.upload(DOCTOR_USER_ID,
                APPOINTMENT_ID, new MockMultipartFile("file", "empty.pdf", "application/pdf",
                        new byte[0])));

        byte[] tooLarge = new byte[(int) DocumentFileValidator.MAX_FILE_SIZE_BYTES + 1];
        tooLarge[0] = '%';
        tooLarge[1] = 'P';
        tooLarge[2] = 'D';
        tooLarge[3] = 'F';
        tooLarge[4] = '-';
        assertThrows(PayloadTooLargeException.class, () -> service.upload(DOCTOR_USER_ID,
                APPOINTMENT_ID, new MockMultipartFile("file", "large.pdf", "application/pdf",
                        tooLarge)));

        assertThrows(UnsupportedMediaTypeException.class, () -> service.upload(DOCTOR_USER_ID,
                APPOINTMENT_ID, new MockMultipartFile("file", "page.html", "text/html",
                        "<html></html>".getBytes(StandardCharsets.UTF_8))));
        assertThrows(UnsupportedMediaTypeException.class, () -> service.upload(DOCTOR_USER_ID,
                APPOINTMENT_ID, new MockMultipartFile("file", "fake.pdf", "application/pdf",
                        "not a real pdf".getBytes(StandardCharsets.UTF_8))));
        assertThrows(UnsupportedMediaTypeException.class, () -> service.upload(DOCTOR_USER_ID,
                APPOINTMENT_ID, new MockMultipartFile("file", "fake.png", "image/png", PDF)));
        assertThrows(FieldValidationException.class,
                () -> service.upload(DOCTOR_USER_ID, APPOINTMENT_ID, pdfFile("../../x.pdf")));
        assertThrows(FieldValidationException.class,
                () -> service.upload(DOCTOR_USER_ID, APPOINTMENT_ID, pdfFile("a/b.pdf")));

        verifyNothingStored();
        verifyNoInteractions(appointmentRepository);
    }

    @Test
    @DisplayName("metadata save failure removes the already stored object")
    void storageIsCleanedUpWhenMetadataSaveFails() {
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1");
        when(documentRepository.saveAndFlush(any(PrescriptionDocument.class)))
                .thenThrow(new DataIntegrityViolationException("constraint"));

        assertThrows(DataIntegrityViolationException.class,
                () -> service.upload(DOCTOR_USER_ID, APPOINTMENT_ID, pdfFile("test.pdf")));

        verify(storage).delete("appointments/501/key-1");
    }

    @Test
    @DisplayName("transaction rollback cleans up an object after a commit-time failure")
    void rollbackDeletesStoredObject() {
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1");
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.upload(DOCTOR_USER_ID, APPOINTMENT_ID, pdfFile("test.pdf"));
            verify(storage, never()).delete(anyString());

            List<TransactionSynchronization> synchronizations =
                    List.copyOf(TransactionSynchronizationManager.getSynchronizations());
            assertFalse(synchronizations.isEmpty());
            synchronizations.forEach(synchronization ->
                    synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

            verify(storage).delete("appointments/501/key-1");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("a committed transaction keeps the stored object")
    void committedTransactionKeepsStoredObject() {
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1");
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.upload(DOCTOR_USER_ID, APPOINTMENT_ID, pdfFile("test.pdf"));
            List<TransactionSynchronization> synchronizations =
                    List.copyOf(TransactionSynchronizationManager.getSynchronizations());
            synchronizations.forEach(synchronization ->
                    synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));

            verify(storage, never()).delete(anyString());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("an unknown transaction outcome keeps the object because commit may have succeeded")
    void unknownTransactionStatusKeepsStoredObject() {
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1");
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.upload(DOCTOR_USER_ID, APPOINTMENT_ID, pdfFile("test.pdf"));
            List<TransactionSynchronization> synchronizations =
                    List.copyOf(TransactionSynchronizationManager.getSynchronizations());
            assertFalse(synchronizations.isEmpty());
            synchronizations.forEach(synchronization ->
                    synchronization.afterCompletion(TransactionSynchronization.STATUS_UNKNOWN));

            verify(storage, never()).delete(anyString());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("list returns safe metadata for parties, rejects non-parties and logs no VIEW")
    void listIsScopedToAppointmentPartiesAndLogsNothing() {
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, OTHER_PATIENT_ID))
                .thenReturn(Optional.empty());
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, OTHER_DOCTOR_USER_ID))
                .thenReturn(Optional.empty());
        when(documentRepository.findByAppointmentIdOrderByUploadedAtAscIdAsc(APPOINTMENT_ID))
                .thenReturn(List.of(document));

        List<PrescriptionDocumentResponse> patientList =
                service.listForAppointment(PATIENT_ID, APPOINTMENT_ID);
        assertEquals(1, patientList.size());
        assertEquals(DOCUMENT_ID, patientList.get(0).id());
        assertEquals("prescription.pdf", patientList.get(0).fileName());
        assertEquals(1, service.listForAppointment(DOCTOR_USER_ID, APPOINTMENT_ID).size());

        assertThrows(ResourceNotFoundException.class,
                () -> service.listForAppointment(OTHER_PATIENT_ID, APPOINTMENT_ID));
        assertThrows(ResourceNotFoundException.class,
                () -> service.listForAppointment(OTHER_DOCTOR_USER_ID, APPOINTMENT_ID));

        verifyNoInteractions(accessLogRepository);
    }

    @Test
    @DisplayName("view logs one VIEW for the patient and one for the assigned doctor")
    void viewLogsAuthorizedParties() {
        when(documentRepository.findByIdForParty(DOCUMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(document));
        when(documentRepository.findByIdForParty(DOCUMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(document));

        assertEquals(DOCUMENT_ID, service.view(PATIENT_ID, DOCUMENT_ID).id());
        assertEquals(DOCUMENT_ID, service.view(DOCTOR_USER_ID, DOCUMENT_ID).id());

        ArgumentCaptor<PrescriptionDocumentAccessLog> logs =
                ArgumentCaptor.forClass(PrescriptionDocumentAccessLog.class);
        verify(accessLogRepository, times(2)).save(logs.capture());
        verifyNoMoreInteractions(accessLogRepository);
        List<PrescriptionDocumentAccessLog> all = logs.getAllValues();
        assertEquals(DocumentAccessAction.VIEW, all.get(0).getAction());
        assertEquals(PATIENT_ID, all.get(0).getAccessedBy().getId());
        assertEquals(DOCUMENT_ID, all.get(0).getPrescriptionDocument().getId());
        assertEquals(NOW, all.get(0).getAccessedAt());
        assertEquals(DocumentAccessAction.VIEW, all.get(1).getAction());
        assertEquals(DOCTOR_USER_ID, all.get(1).getAccessedBy().getId());
        assertEquals(DOCUMENT_ID, all.get(1).getPrescriptionDocument().getId());
        assertEquals(NOW, all.get(1).getAccessedAt());
    }

    @Test
    @DisplayName("view rejects unrelated users without logging")
    void viewRejectsNonParties() {
        when(documentRepository.findByIdForParty(DOCUMENT_ID, OTHER_PATIENT_ID))
                .thenReturn(Optional.empty());
        when(documentRepository.findByIdForParty(DOCUMENT_ID, OTHER_DOCTOR_USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.view(OTHER_PATIENT_ID, DOCUMENT_ID));
        assertThrows(ResourceNotFoundException.class,
                () -> service.view(OTHER_DOCTOR_USER_ID, DOCUMENT_ID));

        verifyNoInteractions(accessLogRepository);
    }

    @Test
    @DisplayName("download returns bytes and logs DOWNLOAD for patient and assigned doctor")
    void downloadLogsAuthorizedParties() {
        when(documentRepository.findByIdForParty(DOCUMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(document));
        when(documentRepository.findByIdForParty(DOCUMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(document));
        when(storage.load("appointments/501/key-1")).thenReturn(PDF);

        PrescriptionDocumentService.DownloadedFile patientFile =
                service.download(PATIENT_ID, DOCUMENT_ID);
        PrescriptionDocumentService.DownloadedFile doctorFile =
                service.download(DOCTOR_USER_ID, DOCUMENT_ID);

        assertEquals("prescription.pdf", patientFile.fileName());
        assertEquals("application/pdf", doctorFile.mimeType());
        assertArrayEquals(PDF, doctorFile.content());

        ArgumentCaptor<PrescriptionDocumentAccessLog> logs =
                ArgumentCaptor.forClass(PrescriptionDocumentAccessLog.class);
        verify(accessLogRepository, times(2)).save(logs.capture());
        verifyNoMoreInteractions(accessLogRepository);
        assertEquals(DocumentAccessAction.DOWNLOAD, logs.getAllValues().get(0).getAction());
        assertEquals(PATIENT_ID, logs.getAllValues().get(0).getAccessedBy().getId());
        assertEquals(DocumentAccessAction.DOWNLOAD, logs.getAllValues().get(1).getAction());
        assertEquals(DOCTOR_USER_ID, logs.getAllValues().get(1).getAccessedBy().getId());
    }

    @Test
    @DisplayName("download rejects unrelated users without reading storage or logging")
    void downloadRejectsNonParties() {
        when(documentRepository.findByIdForParty(DOCUMENT_ID, OTHER_PATIENT_ID))
                .thenReturn(Optional.empty());
        when(documentRepository.findByIdForParty(DOCUMENT_ID, OTHER_DOCTOR_USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.download(OTHER_PATIENT_ID, DOCUMENT_ID));
        assertThrows(ResourceNotFoundException.class,
                () -> service.download(OTHER_DOCTOR_USER_ID, DOCUMENT_ID));

        verify(storage, never()).load(anyString());
        verifyNoInteractions(accessLogRepository);
    }

    @Test
    @DisplayName("failed file read does not write a misleading DOWNLOAD log")
    void failedDownloadDoesNotLogAccess() {
        when(documentRepository.findByIdForParty(DOCUMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(document));
        when(storage.load("appointments/501/key-1"))
                .thenThrow(new ResourceNotFoundException("فایل سندی یافت نشد"));

        assertThrows(ResourceNotFoundException.class,
                () -> service.download(DOCTOR_USER_ID, DOCUMENT_ID));

        verifyNoInteractions(accessLogRepository);
    }

    @Test
    @DisplayName("response exposes no storage key, path or URL field")
    void responseDoesNotExposeStorageInformation() {
        when(documentRepository.findByIdForParty(DOCUMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(document));

        PrescriptionDocumentResponse response = service.view(PATIENT_ID, DOCUMENT_ID);

        assertNotNull(response);
        assertEquals(6, PrescriptionDocumentResponse.class.getRecordComponents().length);
        for (var component : PrescriptionDocumentResponse.class.getRecordComponents()) {
            String name = component.getName().toLowerCase();
            assertFalse(name.contains("storage"));
            assertFalse(name.contains("url"));
            assertFalse(name.contains("path"));
        }
    }
}

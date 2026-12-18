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

import ir.ArkByte.hamyar.appointment.api.dto.MedicalDocumentResponse;
import ir.ArkByte.hamyar.appointment.config.MedicalDocumentProperties;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.DocumentAccessAction;
import ir.ArkByte.hamyar.appointment.domain.DocumentAccessLog;
import ir.ArkByte.hamyar.appointment.domain.MedicalDocument;
import ir.ArkByte.hamyar.appointment.mapper.MedicalDocumentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.DocumentAccessLogRepository;
import ir.ArkByte.hamyar.appointment.repository.MedicalDocumentRepository;
import ir.ArkByte.hamyar.appointment.service.DocumentFileValidator;
import ir.ArkByte.hamyar.appointment.service.MedicalDocumentService;
import ir.ArkByte.hamyar.appointment.service.MedicalDocumentStorage;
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

/** Authorization, validation, storage and access-log rules of medical documents. */
@ExtendWith(MockitoExtension.class)
class MedicalDocumentServiceTest {

    private static final long PATIENT_ID = 10L;
    private static final long OTHER_PATIENT_ID = 11L;
    private static final long DOCTOR_USER_ID = 20L;
    private static final long OTHER_DOCTOR_USER_ID = 21L;
    private static final long APPOINTMENT_ID = 501L;
    private static final long DOCUMENT_ID = 77L;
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
    @Mock private MedicalDocumentRepository documentRepository;
    @Mock private DocumentAccessLogRepository accessLogRepository;
    @Mock private MedicalDocumentStorage storage;
    @Mock private AuditService auditService;

    private MedicalDocumentService service;
    private User patient;
    private Doctor doctor;
    private Appointment appointment;
    private MedicalDocument document;

    @BeforeEach
    void setUp() {
        service = new MedicalDocumentService(appointmentRepository, documentRepository,
                accessLogRepository, storage, new MedicalDocumentMapper(), auditService,
                new MedicalDocumentProperties(), Clock.fixed(NOW, ZoneOffset.UTC),
                new DocumentFileValidator());

        patient = TestFixtures.user(PATIENT_ID, RoleName.PATIENT);
        User doctorUser = TestFixtures.user(DOCTOR_USER_ID, RoleName.DOCTOR);
        Specialty specialty = TestFixtures.specialty(3, "Cardiology");
        doctor = TestFixtures.doctor(20L, doctorUser, specialty);
        appointment = TestFixtures.appointment(APPOINTMENT_ID, patient, doctor,
                TestFixtures.slot(5L, doctor), null);
        appointment.setStartAt(NOW.plusSeconds(86_400));
        appointment.setEndAt(NOW.plusSeconds(86_400 + 1800));
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setSessionType(ConsultationType.VIRTUAL);

        document = new MedicalDocument(appointment, patient, "test.pdf",
                "appointments/501/key-1", "application/pdf", PDF.length);
        TestFixtures.setField(document, "id", DOCUMENT_ID);
        TestFixtures.setField(document, "uploadedAt", NOW);
        lenient().when(documentRepository.saveAndFlush(any(MedicalDocument.class)))
                .thenAnswer(call -> {
                    MedicalDocument saved = call.getArgument(0);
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
        when(appointmentRepository.findByIdAndPatientIdForUpdate(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
    }

    private void verifyNothingStored() {
        verifyNoInteractions(storage, auditService, accessLogRepository);
        verify(documentRepository, never()).saveAndFlush(any(MedicalDocument.class));
    }

    @Test
    @DisplayName("a patient uploads a valid PDF and storage uses an opaque server key")
    void patientUploadsValidPdf() {
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1");

        MedicalDocumentResponse response = service.upload(PATIENT_ID, APPOINTMENT_ID,
                pdfFile("test.pdf"));

        assertEquals(DOCUMENT_ID, response.id());
        assertEquals(APPOINTMENT_ID, response.appointmentId());
        assertEquals("test.pdf", response.fileName());
        assertEquals("application/pdf", response.mimeType());
        assertEquals((long) PDF.length, response.fileSize());
        assertEquals(NOW, response.uploadedAt());

        ArgumentCaptor<byte[]> storedBytes = ArgumentCaptor.forClass(byte[].class);
        verify(storage).store(eq(APPOINTMENT_ID), storedBytes.capture());
        assertArrayEquals(PDF, storedBytes.getValue());

        ArgumentCaptor<MedicalDocument> saved =
                ArgumentCaptor.forClass(MedicalDocument.class);
        verify(documentRepository).saveAndFlush(saved.capture());
        assertEquals(PATIENT_ID, saved.getValue().getUploadedBy().getId());
        assertEquals(APPOINTMENT_ID, saved.getValue().getAppointment().getId());
        assertEquals("appointments/501/key-1", saved.getValue().getStorageKey());
        assertFalse(saved.getValue().getStorageKey().contains("test.pdf"));
        assertFalse(saved.getValue().getStorageKey().contains(".."));

        InOrder order = inOrder(auditService, documentRepository);
        order.verify(auditService).recordActor(PATIENT_ID);
        order.verify(documentRepository).saveAndFlush(any(MedicalDocument.class));
    }

    @Test
    @DisplayName("valid PNG and JPEG files are accepted")
    void acceptsPngAndJpeg() {
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1", "appointments/501/key-2");

        MedicalDocumentResponse png = service.upload(PATIENT_ID, APPOINTMENT_ID,
                new MockMultipartFile("file", "scan.png", "image/png", imageBytes("png")));
        MedicalDocumentResponse jpeg = service.upload(PATIENT_ID, APPOINTMENT_ID,
                new MockMultipartFile("file", "photo.jpg", "image/jpeg; charset=binary",
                        imageBytes("jpg")));

        assertEquals("image/png", png.mimeType());
        assertEquals("image/jpeg", jpeg.mimeType());
    }

    @Test
    @DisplayName("another patient cannot upload to a foreign appointment")
    void foreignPatientCannotUpload() {
        when(appointmentRepository.findByIdAndPatientIdForUpdate(APPOINTMENT_ID, OTHER_PATIENT_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.upload(OTHER_PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf")));

        verifyNoInteractions(storage, documentRepository, auditService, accessLogRepository);
    }

    @Test
    @DisplayName("the doctor of the appointment cannot use the patient upload path")
    void doctorCannotUsePatientUpload() {
        when(appointmentRepository.findByIdAndPatientIdForUpdate(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.upload(DOCTOR_USER_ID, APPOINTMENT_ID, pdfFile("test.pdf")));

        verifyNoInteractions(storage, documentRepository, auditService, accessLogRepository);
    }

    @Test
    @DisplayName("an in-person appointment rejects document upload")
    void inPersonAppointmentRejectsUpload() {
        appointment.setSessionType(ConsultationType.IN_PERSON);
        ownedAppointment();

        assertThrows(BusinessRuleViolationException.class,
                () -> service.upload(PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf")));

        verifyNothingStored();
    }

    @Test
    @DisplayName("cancelled, completed, expired and past appointments reject upload")
    void inactiveOrPastAppointmentRejectsUpload() {
        for (AppointmentStatus status : List.of(AppointmentStatus.CANCELLED,
                AppointmentStatus.COMPLETED, AppointmentStatus.EXPIRED)) {
            appointment.setStartAt(NOW.plusSeconds(86_400));
            appointment.setStatus(status);
            ownedAppointment();
            assertThrows(ConflictException.class,
                    () -> service.upload(PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf")));
        }
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment.setStartAt(NOW.minusSeconds(1));
        ownedAppointment();
        assertThrows(ConflictException.class,
                () -> service.upload(PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf")));

        verifyNothingStored();
    }

    @Test
    @DisplayName("the per-appointment quota blocks further uploads")
    void uploadQuotaIsEnforced() {
        ownedAppointment();
        when(documentRepository.countByAppointmentId(APPOINTMENT_ID)).thenReturn(10L);

        assertThrows(BusinessRuleViolationException.class,
                () -> service.upload(PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf")));

        verifyNothingStored();
    }

    @Test
    @DisplayName("empty, over-limit, unsupported and disguised files are rejected before the lock and storage")
    void rejectsInvalidFiles() {
        assertThrows(FieldValidationException.class, () -> service.upload(PATIENT_ID,
                APPOINTMENT_ID, new MockMultipartFile("file", "empty.pdf", "application/pdf",
                        new byte[0])));

        byte[] tooLarge = new byte[(int) MedicalDocumentService.MAX_FILE_SIZE_BYTES + 1];
        tooLarge[0] = '%';
        tooLarge[1] = 'P';
        tooLarge[2] = 'D';
        tooLarge[3] = 'F';
        tooLarge[4] = '-';
        assertThrows(PayloadTooLargeException.class, () -> service.upload(PATIENT_ID,
                APPOINTMENT_ID, new MockMultipartFile("file", "large.pdf", "application/pdf",
                        tooLarge)));

        assertThrows(UnsupportedMediaTypeException.class, () -> service.upload(PATIENT_ID,
                APPOINTMENT_ID, new MockMultipartFile("file", "script.html", "text/html",
                        "<html></html>".getBytes(StandardCharsets.UTF_8))));
        assertThrows(UnsupportedMediaTypeException.class, () -> service.upload(PATIENT_ID,
                APPOINTMENT_ID, new MockMultipartFile("file", "fake.pdf", "application/pdf",
                        "not a real pdf".getBytes(StandardCharsets.UTF_8))));
        assertThrows(UnsupportedMediaTypeException.class, () -> service.upload(PATIENT_ID,
                APPOINTMENT_ID, new MockMultipartFile("file", "fake.png", "image/png", PDF)));

        verifyNothingStored();
        verifyNoInteractions(appointmentRepository);
    }

    @Test
    @DisplayName("malformed PDF, PNG and JPEG structures are rejected")
    void rejectsMalformedStructuredFiles() {
        byte[] png = imageBytes("png");
        byte[] jpeg = imageBytes("jpg");
        byte[] pngBadCrc = png.clone();
        pngBadCrc[pngBadCrc.length - 1] ^= 0x01;
        byte[] truncatedJpeg = java.util.Arrays.copyOf(jpeg, jpeg.length - 2);

        byte[] pdfWithPrefixOnly = "%PDF-1.4\n<html><script>alert(1)</script></html>"
                .getBytes(StandardCharsets.US_ASCII);
        byte[] pdfMissingEndObj = "%PDF-1.4\n1 0 obj\n<<>>\nstartxref\n0\n%%EOF\n"
                .getBytes(StandardCharsets.US_ASCII);
        byte[] fakeJpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9};
        byte[] truncatedPng = java.util.Arrays.copyOf(png, png.length - 4);

        for (MockMultipartFile file : List.of(
                new MockMultipartFile("file", "polyglot.pdf", "application/pdf", pdfWithPrefixOnly),
                new MockMultipartFile("file", "broken.pdf", "application/pdf", pdfMissingEndObj),
                new MockMultipartFile("file", "broken.png", "image/png", pngBadCrc),
                new MockMultipartFile("file", "truncated.png", "image/png", truncatedPng),
                new MockMultipartFile("file", "broken.jpg", "image/jpeg", fakeJpeg),
                new MockMultipartFile("file", "truncated.jpg", "image/jpeg", truncatedJpeg))) {
            assertThrows(UnsupportedMediaTypeException.class,
                    () -> service.upload(PATIENT_ID, APPOINTMENT_ID, file),
                    "expected malformed file rejection: " + file.getOriginalFilename());
        }

        verifyNothingStored();
        verifyNoInteractions(appointmentRepository);
    }

    @Test
    @DisplayName("unsafe or oversized file names are rejected before the lock and storage")
    void rejectsUnsafeFileNames() {
        for (String name : List.of("../../x.pdf", "a/b.pdf", "a\\b.pdf", "a..b.pdf", " ",
                "x".repeat(252) + ".pdf", "bad\u0000name.pdf", "line\nbreak.pdf")) {
            assertThrows(FieldValidationException.class,
                    () -> service.upload(PATIENT_ID, APPOINTMENT_ID, pdfFile(name)),
                    "expected rejection for file name: " + name);
        }
        verifyNothingStored();
        verifyNoInteractions(appointmentRepository);
    }

    @Test
    @DisplayName("metadata save failure removes the already stored object")
    void storageIsCleanedUpWhenMetadataSaveFails() {
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1");
        when(documentRepository.saveAndFlush(any(MedicalDocument.class)))
                .thenThrow(new DataIntegrityViolationException("constraint"));

        assertThrows(DataIntegrityViolationException.class,
                () -> service.upload(PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf")));

        verify(storage).delete("appointments/501/key-1");
    }

    @Test
    @DisplayName("transaction rollback cleans up an object after a commit-time failure")
    void rollbackAfterCommitFailureDeletesStoredObject() {
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1");
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.upload(PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf"));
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
            service.upload(PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf"));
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
    @DisplayName("an unknown transaction outcome keeps the stored object because the commit may have succeeded")
    void unknownTransactionStatusKeepsStoredObject() {
        ownedAppointment();
        when(storage.store(eq(APPOINTMENT_ID), any(byte[].class)))
                .thenReturn("appointments/501/key-1");
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.upload(PATIENT_ID, APPOINTMENT_ID, pdfFile("test.pdf"));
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
    @DisplayName("list returns safe metadata for a party, rejects non-parties and logs no VIEW")
    void listIsScopedToAppointmentParties() {
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));
        when(documentRepository.findByAppointmentIdOrderByUploadedAtAscIdAsc(APPOINTMENT_ID))
                .thenReturn(List.of(document));

        List<MedicalDocumentResponse> patientList =
                service.listForAppointment(PATIENT_ID, APPOINTMENT_ID);
        assertEquals(1, patientList.size());
        assertEquals(DOCUMENT_ID, patientList.get(0).id());
        assertEquals("test.pdf", patientList.get(0).fileName());

        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));
        assertEquals(1, service.listForAppointment(DOCTOR_USER_ID, APPOINTMENT_ID).size());

        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, OTHER_PATIENT_ID))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> service.listForAppointment(OTHER_PATIENT_ID, APPOINTMENT_ID));

        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, OTHER_DOCTOR_USER_ID))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> service.listForAppointment(OTHER_DOCTOR_USER_ID, APPOINTMENT_ID));

        verifyNoInteractions(accessLogRepository);
    }

    @Test
    @DisplayName("view logs exactly one VIEW only for an authorized party")
    void viewLogsAuthorizedAccess() {
        when(documentRepository.findByIdForParty(DOCUMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(document));

        MedicalDocumentResponse response = service.view(PATIENT_ID, DOCUMENT_ID);
        assertEquals(DOCUMENT_ID, response.id());

        ArgumentCaptor<DocumentAccessLog> log = ArgumentCaptor.forClass(DocumentAccessLog.class);
        verify(accessLogRepository).save(log.capture());
        verifyNoMoreInteractions(accessLogRepository);
        assertEquals(DocumentAccessAction.VIEW, log.getValue().getAction());
        assertEquals(PATIENT_ID, log.getValue().getAccessedBy().getId());
        assertEquals(NOW, log.getValue().getAccessedAt());
    }

    @Test
    @DisplayName("view rejects a foreign patient or another doctor without logging")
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
    @DisplayName("download returns bytes and logs exactly one DOWNLOAD for the assigned doctor")
    void downloadLogsAssignedDoctor() {
        when(documentRepository.findByIdForParty(DOCUMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(document));
        when(storage.load("appointments/501/key-1")).thenReturn(PDF);

        MedicalDocumentService.DownloadedFile file =
                service.download(DOCTOR_USER_ID, DOCUMENT_ID);

        assertEquals("test.pdf", file.fileName());
        assertEquals("application/pdf", file.mimeType());
        assertArrayEquals(PDF, file.content());

        ArgumentCaptor<DocumentAccessLog> log = ArgumentCaptor.forClass(DocumentAccessLog.class);
        verify(accessLogRepository).save(log.capture());
        verifyNoMoreInteractions(accessLogRepository);
        assertEquals(DocumentAccessAction.DOWNLOAD, log.getValue().getAction());
        assertEquals(DOCTOR_USER_ID, log.getValue().getAccessedBy().getId());
    }

    @Test
    @DisplayName("download rejects a foreign patient or another doctor without reading storage")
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
    @DisplayName("view response has no storage key or physical URL field")
    void responseDoesNotExposeStorageKey() {
        when(documentRepository.findByIdForParty(DOCUMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(document));

        MedicalDocumentResponse response = service.view(PATIENT_ID, DOCUMENT_ID);

        assertNotNull(response);
        assertEquals(6, MedicalDocumentResponse.class.getRecordComponents().length);
        for (var component : MedicalDocumentResponse.class.getRecordComponents()) {
            assertFalse(component.getName().toLowerCase().contains("storage"));
            assertFalse(component.getName().toLowerCase().contains("url"));
            assertFalse(component.getName().toLowerCase().contains("path"));
        }
    }
}

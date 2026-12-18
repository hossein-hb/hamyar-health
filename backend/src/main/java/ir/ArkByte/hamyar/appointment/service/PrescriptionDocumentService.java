package ir.ArkByte.hamyar.appointment.service;

import java.time.Clock;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.appointment.api.dto.PrescriptionDocumentResponse;
import ir.ArkByte.hamyar.appointment.config.PrescriptionDocumentProperties;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.DocumentAccessAction;
import ir.ArkByte.hamyar.appointment.domain.PrescriptionDocument;
import ir.ArkByte.hamyar.appointment.domain.PrescriptionDocumentAccessLog;
import ir.ArkByte.hamyar.appointment.mapper.PrescriptionDocumentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.PrescriptionDocumentAccessLogRepository;
import ir.ArkByte.hamyar.appointment.repository.PrescriptionDocumentRepository;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.user.domain.User;

/**
 * Prescription documents uploaded by the assigned doctor of a COMPLETED appointment.
 *
 * <p>File validation runs before the appointment row lock; the lock covers the authorization,
 * status check, quota check, storage write and metadata insert. Listing, metadata and download
 * are limited to the appointment's patient and assigned doctor. Listing records no access event;
 * explicit metadata views and downloads record one dedicated access-log row each. Uploaded files
 * are immutable and retained; no edit, delete, cancellation or replacement endpoint exists.</p>
 */
@Service
@Transactional(readOnly = true)
public class PrescriptionDocumentService {

    private final AppointmentRepository appointmentRepository;
    private final PrescriptionDocumentRepository documentRepository;
    private final PrescriptionDocumentAccessLogRepository accessLogRepository;
    private final MedicalDocumentStorage storage;
    private final PrescriptionDocumentMapper mapper;
    private final AuditService auditService;
    private final PrescriptionDocumentProperties properties;
    private final Clock clock;
    private final DocumentFileValidator fileValidator;

    public PrescriptionDocumentService(AppointmentRepository appointmentRepository,
                                       PrescriptionDocumentRepository documentRepository,
                                       PrescriptionDocumentAccessLogRepository accessLogRepository,
                                       MedicalDocumentStorage storage,
                                       PrescriptionDocumentMapper mapper,
                                       AuditService auditService,
                                       PrescriptionDocumentProperties properties,
                                       Clock clock,
                                       DocumentFileValidator fileValidator) {
        this.appointmentRepository = appointmentRepository;
        this.documentRepository = documentRepository;
        this.accessLogRepository = accessLogRepository;
        this.storage = storage;
        this.mapper = mapper;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
        this.fileValidator = fileValidator;
    }

    /** POST /appointments/{id}/prescription-documents - doctor upload to own completed visit. */
    @Transactional
    public PrescriptionDocumentResponse upload(Long userId, Long appointmentId, MultipartFile file) {
        // Validate before taking the row lock so a slow or malformed upload never blocks others.
        DocumentFileValidator.ValidatedFile validated = fileValidator.validate(file, "نسخه");

        Appointment appointment = appointmentRepository
                .findByIdAndDoctorUserIdForUpdate(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        if (appointment.getStatus() != AppointmentStatus.COMPLETED) {
            throw ConflictException.invalidState(
                    "صدور نسخه فقط برای نوبت تکمیل‌شده مجاز است");
        }
        if (documentRepository.countByAppointmentId(appointmentId)
                >= properties.getMaxPerAppointment()) {
            throw new BusinessRuleViolationException(
                    "حداکثر تعداد نسخه‌های مجاز برای هر نوبت "
                            + properties.getMaxPerAppointment() + " فایل است");
        }

        // Keep the storage write inside the row lock so the quota check and metadata insert are
        // one atomic step under concurrent uploads.
        String storageKey = storage.store(appointmentId, validated.content());
        DocumentUploadCleanup.registerRollbackCleanup(storage, storageKey);
        try {
            PrescriptionDocument document = new PrescriptionDocument(appointment,
                    appointment.getDoctor().getUser(), validated.fileName(), storageKey,
                    validated.mimeType(), validated.content().length);
            auditService.recordActor(userId);
            PrescriptionDocument saved = documentRepository.saveAndFlush(document);
            return mapper.toResponse(saved);
        } catch (RuntimeException exception) {
            storage.delete(storageKey);
            throw exception;
        }
    }

    /**
     * GET /appointments/{id}/prescription-documents - metadata list for a party of the
     * appointment. This is discovery only and records no {@code VIEW} event.
     */
    public List<PrescriptionDocumentResponse> listForAppointment(Long userId, Long appointmentId) {
        appointmentRepository.findByIdForParty(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        return documentRepository.findByAppointmentIdOrderByUploadedAtAscIdAsc(appointmentId)
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    /** GET /prescription-documents/{id} - authorized metadata view, recorded once as VIEW. */
    @Transactional
    public PrescriptionDocumentResponse view(Long userId, Long documentId) {
        PrescriptionDocument document = requirePartyDocument(userId, documentId);
        recordAccess(document, userId, DocumentAccessAction.VIEW);
        return mapper.toResponse(document);
    }

    /** GET /prescription-documents/{id}/download - authorized bytes, recorded once as DOWNLOAD. */
    @Transactional
    public DownloadedFile download(Long userId, Long documentId) {
        PrescriptionDocument document = requirePartyDocument(userId, documentId);
        byte[] content = storage.load(document.getStorageKey());
        recordAccess(document, userId, DocumentAccessAction.DOWNLOAD);
        return new DownloadedFile(document.getFileName(), document.getMimeType(), content);
    }

    private PrescriptionDocument requirePartyDocument(Long userId, Long documentId) {
        return documentRepository.findByIdForParty(documentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نسخه‌ای یافت نشد"));
    }

    private void recordAccess(PrescriptionDocument document, Long userId,
                              DocumentAccessAction action) {
        Appointment appointment = document.getAppointment();
        User actor = appointment.getPatient().getId().equals(userId)
                ? appointment.getPatient()
                : appointment.getDoctor().getUser();
        PrescriptionDocumentAccessLog log =
                new PrescriptionDocumentAccessLog(document, actor, action);
        log.setAccessedAt(clock.instant());
        accessLogRepository.save(log);
    }

    /** Bytes and safe metadata needed to build a download response. */
    public record DownloadedFile(String fileName, String mimeType, byte[] content) {
    }
}

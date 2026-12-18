package ir.ArkByte.hamyar.appointment.service;

import java.time.Clock;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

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
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.user.domain.User;

/**
 * Medical documents of virtual appointments (ERD D19).
 *
 * <p>Only the patient of an active future virtual appointment may upload. File validation runs
 * before the appointment row lock is taken; the lock covers the quota check, the storage write and
 * the metadata insert so the per-appointment quota cannot be bypassed by concurrent requests.
 * Listing, metadata and download are limited to the appointment's patient and its assigned
 * doctor. Listing is metadata discovery and records no access event; an explicit metadata view
 * records one {@code VIEW} row and a download records one {@code DOWNLOAD} row. No delete endpoint
 * exists: medical records are retained.</p>
 */
@Service
@Transactional(readOnly = true)
public class MedicalDocumentService {

    /** 10 MiB, matching {@code ck_meddocs_size}. */
    public static final long MAX_FILE_SIZE_BYTES = DocumentFileValidator.MAX_FILE_SIZE_BYTES;

    private static final Set<AppointmentStatus> UPLOADABLE_STATUSES = Set.of(
            AppointmentStatus.PENDING,
            AppointmentStatus.PENDING_PAYMENT,
            AppointmentStatus.CONFIRMED);

    private final AppointmentRepository appointmentRepository;
    private final MedicalDocumentRepository documentRepository;
    private final DocumentAccessLogRepository accessLogRepository;
    private final MedicalDocumentStorage storage;
    private final MedicalDocumentMapper mapper;
    private final AuditService auditService;
    private final MedicalDocumentProperties properties;
    private final Clock clock;
    private final DocumentFileValidator fileValidator;

    public MedicalDocumentService(AppointmentRepository appointmentRepository,
                                  MedicalDocumentRepository documentRepository,
                                  DocumentAccessLogRepository accessLogRepository,
                                  MedicalDocumentStorage storage,
                                  MedicalDocumentMapper mapper,
                                  AuditService auditService,
                                  MedicalDocumentProperties properties,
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

    /** POST /appointments/{id}/documents - patient upload to an owned future virtual visit. */
    @Transactional
    public MedicalDocumentResponse upload(Long userId, Long appointmentId, MultipartFile file) {
        // Validation is CPU and memory work that needs no database state. Do it before taking the
        // appointment row lock so a slow or malformed upload does not block other uploads.
        DocumentFileValidator.ValidatedFile validated =
                fileValidator.validate(file, "مدرک پزشکی", "مدرک");

        Appointment appointment = appointmentRepository
                .findByIdAndPatientIdForUpdate(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        if (appointment.getSessionType() != ConsultationType.VIRTUAL) {
            throw new BusinessRuleViolationException(
                    "بارگذاری مدرک پزشکی فقط برای نوبت ویزیت مجازی مجاز است");
        }
        if (!UPLOADABLE_STATUSES.contains(appointment.getStatus())
                || !appointment.getStartAt().isAfter(clock.instant())) {
            throw ConflictException.invalidState(
                    "بارگذاری مدرک پزشکی فقط پیش از شروع نوبت فعال مجازی مجاز است");
        }
        if (documentRepository.countByAppointmentId(appointmentId)
                >= properties.getMaxPerAppointment()) {
            throw new BusinessRuleViolationException(
                    "حداکثر تعداد مدارک مجاز برای هر نوبت "
                            + properties.getMaxPerAppointment() + " فایل است");
        }

        // The storage write stays inside the row lock: the quota check and the metadata insert
        // must be one atomic step, otherwise two concurrent uploads could both pass the count.
        String storageKey = storage.store(appointmentId, validated.content());
        DocumentUploadCleanup.registerRollbackCleanup(storage, storageKey);
        try {
            MedicalDocument document = new MedicalDocument(appointment, appointment.getPatient(),
                    validated.fileName(), storageKey, validated.mimeType(), validated.content().length);
            auditService.recordActor(userId);
            MedicalDocument saved = documentRepository.saveAndFlush(document);
            return mapper.toResponse(saved);
        } catch (RuntimeException exception) {
            storage.delete(storageKey);
            throw exception;
        }
    }

    /**
     * GET /appointments/{id}/documents - metadata list for a party of the appointment. This is
     * discovery only and does not record {@code VIEW}; an explicit document read does.
     */
    public List<MedicalDocumentResponse> listForAppointment(Long userId, Long appointmentId) {
        appointmentRepository.findByIdForParty(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        return documentRepository.findByAppointmentIdOrderByUploadedAtAscIdAsc(appointmentId)
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    /** GET /documents/{id} - authorized metadata view, recorded once as VIEW. */
    @Transactional
    public MedicalDocumentResponse view(Long userId, Long documentId) {
        MedicalDocument document = requirePartyDocument(userId, documentId);
        recordAccess(document, userId, DocumentAccessAction.VIEW);
        return mapper.toResponse(document);
    }

    /** GET /documents/{id}/download - authorized bytes, recorded once as DOWNLOAD only. */
    @Transactional
    public DownloadedFile download(Long userId, Long documentId) {
        MedicalDocument document = requirePartyDocument(userId, documentId);
        byte[] content = storage.load(document.getStorageKey());
        recordAccess(document, userId, DocumentAccessAction.DOWNLOAD);
        return new DownloadedFile(document.getFileName(), document.getMimeType(), content);
    }

    private MedicalDocument requirePartyDocument(Long userId, Long documentId) {
        return documentRepository.findByIdForParty(documentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("مدرک پزشکی یافت نشد"));
    }

    private void recordAccess(MedicalDocument document, Long userId, DocumentAccessAction action) {
        Appointment appointment = document.getAppointment();
        User actor = appointment.getPatient().getId().equals(userId)
                ? appointment.getPatient()
                : appointment.getDoctor().getUser();
        DocumentAccessLog log = new DocumentAccessLog(document, actor, action);
        log.setAccessedAt(clock.instant());
        accessLogRepository.save(log);
    }

    /** Bytes and safe metadata needed to build a download response. */
    public record DownloadedFile(String fileName, String mimeType, byte[] content) {
    }
}

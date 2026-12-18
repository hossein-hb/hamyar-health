package ir.ArkByte.hamyar.appointment.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.PayloadTooLargeException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.exception.UnsupportedMediaTypeException;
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
    public static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;

    /** Bounds decoded image header dimensions without decoding pixel data. */
    private static final int MAX_IMAGE_DIMENSION = 20_000;
    private static final long MAX_IMAGE_PIXELS = 50_000_000L;
    private static final int PDF_TAIL_SCAN_BYTES = 1024;

    private static final Set<String> ALLOWED_MIME_TYPES =
            Set.of("application/pdf", "image/jpeg", "image/png");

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

    public MedicalDocumentService(AppointmentRepository appointmentRepository,
                                  MedicalDocumentRepository documentRepository,
                                  DocumentAccessLogRepository accessLogRepository,
                                  MedicalDocumentStorage storage,
                                  MedicalDocumentMapper mapper,
                                  AuditService auditService,
                                  MedicalDocumentProperties properties,
                                  Clock clock) {
        this.appointmentRepository = appointmentRepository;
        this.documentRepository = documentRepository;
        this.accessLogRepository = accessLogRepository;
        this.storage = storage;
        this.mapper = mapper;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    /** POST /appointments/{id}/documents - patient upload to an owned future virtual visit. */
    @Transactional
    public MedicalDocumentResponse upload(Long userId, Long appointmentId, MultipartFile file) {
        // Validation is CPU and memory work that needs no database state. Do it before taking the
        // appointment row lock so a slow or malformed upload does not block other uploads.
        ValidatedFile validated = validate(file);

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
        registerRollbackCleanup(storageKey);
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

    /**
     * Removes the stored object only when the transaction explicitly rolled back.
     *
     * <p>{@code STATUS_UNKNOWN} means the commit outcome is not known (for example a connection
     * failure during commit). The metadata row may already be committed, so deleting the file
     * would leave a row that points to a missing object. Keeping the file is the safe choice; an
     * orphaned object is harmless and can be reconciled later. This cleanup does not cover a
     * process crash.</p>
     */
    private void registerRollbackCleanup(String storageKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                    storage.delete(storageKey);
                }
            }
        });
    }

    private ValidatedFile validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new FieldValidationException("file", "فایل مدرک پزشکی الزامی است");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new PayloadTooLargeException("حجم فایل مدرک بیش از ۱۰ مگابایت است");
        }
        String fileName = validateFileName(file.getOriginalFilename());
        String declaredMime = normalizeMime(file.getContentType());
        if (declaredMime == null || !ALLOWED_MIME_TYPES.contains(declaredMime)) {
            throw new UnsupportedMediaTypeException("نوع فایل پشتیبانی نمی‌شود");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("خواندن فایل بارگذاری‌شده ممکن نشد", exception);
        }
        if (content.length == 0) {
            throw new FieldValidationException("file", "فایل مدرک پزشکی خالی است");
        }
        if (content.length > MAX_FILE_SIZE_BYTES) {
            throw new PayloadTooLargeException("حجم فایل مدرک بیش از ۱۰ مگابایت است");
        }
        if (!matchesSignature(declaredMime, content)) {
            throw new UnsupportedMediaTypeException(
                    "محتوای فایل با نوع اعلام‌شده مطابقت ندارد");
        }
        return new ValidatedFile(fileName, declaredMime, content);
    }

    private static String validateFileName(String originalFilename) {
        String fileName = originalFilename == null ? "" : originalFilename.trim();
        if (fileName.isEmpty()
                || fileName.length() > 255
                || fileName.contains("/")
                || fileName.contains("\\")
                || fileName.contains("..")
                || fileName.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7f)) {
            throw new FieldValidationException("file", "نام فایل معتبر نیست");
        }
        return fileName;
    }

    private static String normalizeMime(String contentType) {
        if (contentType == null) {
            return null;
        }
        String base = contentType.split(";", 2)[0].trim().toLowerCase();
        return base.isEmpty() ? null : base;
    }

    private static boolean matchesSignature(String mimeType, byte[] content) {
        return switch (mimeType) {
            case "application/pdf" -> hasValidPdfStructure(content);
            case "image/jpeg" -> hasValidJpegStructure(content);
            case "image/png" -> hasValidPngStructure(content);
            default -> false;
        };
    }

    /**
     * Checks the PDF header version, required object/xref markers and the trailing EOF marker.
     * The project has no PDF parser library, so this is a structural check rather than a full
     * parse.
     */
    private static boolean hasValidPdfStructure(byte[] content) {
        if (content.length < 16
                || content[0] != '%' || content[1] != 'P' || content[2] != 'D'
                || content[3] != 'F' || content[4] != '-') {
            return false;
        }
        String version = new String(content, 5, 3, StandardCharsets.US_ASCII);
        if (!"1.0".equals(version) && !"1.1".equals(version) && !"1.2".equals(version)
                && !"1.3".equals(version) && !"1.4".equals(version) && !"1.5".equals(version)
                && !"1.6".equals(version) && !"1.7".equals(version) && !"2.0".equals(version)) {
            return false;
        }
        if (!isPdfWhitespace(content[8])) {
            return false;
        }
        if (!containsAscii(content, "obj")
                || !containsAscii(content, "endobj")
                || !containsAscii(content, "startxref")) {
            return false;
        }
        int tailStart = Math.max(0, content.length - PDF_TAIL_SCAN_BYTES);
        int lastEof = -1;
        for (int i = tailStart; i <= content.length - 5; i++) {
            if (content[i] == '%' && content[i + 1] == '%' && content[i + 2] == 'E'
                    && content[i + 3] == 'O' && content[i + 4] == 'F') {
                lastEof = i;
            }
        }
        if (lastEof < 0) {
            return false;
        }
        for (int i = lastEof + 5; i < content.length; i++) {
            if (!isPdfWhitespace(content[i])) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasValidJpegStructure(byte[] content) {
        if (content.length < 4
                || (content[0] & 0xFF) != 0xFF
                || (content[1] & 0xFF) != 0xD8
                || (content[2] & 0xFF) != 0xFF
                || (content[content.length - 2] & 0xFF) != 0xFF
                || (content[content.length - 1] & 0xFF) != 0xD9) {
            return false;
        }
        return hasReadableImage(content, "JPEG");
    }

    private static boolean hasValidPngStructure(byte[] content) {
        if (content.length < 8 + 12 + 13 + 12
                || (content[0] & 0xFF) != 0x89 || content[1] != 'P' || content[2] != 'N'
                || content[3] != 'G' || content[4] != 0x0D || content[5] != 0x0A
                || content[6] != 0x1A || content[7] != 0x0A) {
            return false;
        }
        CRC32 crc = new CRC32();
        boolean seenIhdr = false;
        boolean seenIdat = false;
        int offset = 8;
        while (offset + 12 <= content.length) {
            long length = readUnsignedInt(content, offset);
            if (length > content.length - offset - 12) {
                return false;
            }
            int typeStart = offset + 4;
            int dataStart = offset + 8;
            int dataLength = (int) length;
            int crcStart = dataStart + dataLength;
            long expectedCrc = readUnsignedInt(content, crcStart);
            for (int i = 0; i < 4; i++) {
                byte ch = content[typeStart + i];
                if (!((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z'))) {
                    return false;
                }
            }
            crc.reset();
            crc.update(content, typeStart, 4 + dataLength);
            if (crc.getValue() != expectedCrc) {
                return false;
            }
            String type = new String(content, typeStart, 4, StandardCharsets.US_ASCII);
            if (!seenIhdr) {
                if (!"IHDR".equals(type) || dataLength != 13) {
                    return false;
                }
                long width = readUnsignedInt(content, dataStart);
                long height = readUnsignedInt(content, dataStart + 4);
                if (width <= 0 || height <= 0
                        || width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION
                        || width * height > MAX_IMAGE_PIXELS) {
                    return false;
                }
                seenIhdr = true;
            } else if ("IHDR".equals(type)) {
                return false;
            }
            if ("IDAT".equals(type)) {
                seenIdat = true;
            }
            offset = crcStart + 4;
            if ("IEND".equals(type)) {
                if (dataLength != 0 || !seenIdat || offset != content.length) {
                    return false;
                }
                return hasReadableImage(content, "png");
            }
        }
        return false;
    }

    private static boolean hasReadableImage(byte[] content, String expectedFormat) {
        try (ImageInputStream input =
                     ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            if (input == null) {
                return false;
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return false;
            }
            ImageReader reader = readers.next();
            try {
                if (!reader.getFormatName().equalsIgnoreCase(expectedFormat)) {
                    return false;
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                return width > 0 && height > 0
                        && width <= MAX_IMAGE_DIMENSION && height <= MAX_IMAGE_DIMENSION
                        && (long) width * height <= MAX_IMAGE_PIXELS;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException exception) {
            return false;
        }
    }

    private static long readUnsignedInt(byte[] data, int offset) {
        return ((long) (data[offset] & 0xFF) << 24)
                | ((long) (data[offset + 1] & 0xFF) << 16)
                | ((long) (data[offset + 2] & 0xFF) << 8)
                | (data[offset + 3] & 0xFFL);
    }

    private static boolean containsAscii(byte[] content, String needle) {
        byte[] pattern = needle.getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i <= content.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (content[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    private static boolean isPdfWhitespace(byte value) {
        return value == 0 || value == 9 || value == 10 || value == 12 || value == 13
                || value == 32;
    }

    private record ValidatedFile(String fileName, String mimeType, byte[] content) {
    }

    /** Bytes and safe metadata needed to build a download response. */
    public record DownloadedFile(String fileName, String mimeType, byte[] content) {
    }
}

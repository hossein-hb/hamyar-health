package ir.ArkByte.hamyar.appointment.mapper;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.api.dto.PrescriptionDocumentResponse;
import ir.ArkByte.hamyar.appointment.domain.PrescriptionDocument;

/** Safe API projection of prescription document metadata. */
@Component
public class PrescriptionDocumentMapper {

    public PrescriptionDocumentResponse toResponse(PrescriptionDocument document) {
        return new PrescriptionDocumentResponse(
                document.getId(),
                document.getAppointment() == null ? null : document.getAppointment().getId(),
                document.getFileName(),
                document.getMimeType(),
                document.getFileSize() == null ? null : document.getFileSize().longValue(),
                document.getUploadedAt());
    }
}

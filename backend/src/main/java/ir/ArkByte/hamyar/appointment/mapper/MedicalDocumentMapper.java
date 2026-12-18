package ir.ArkByte.hamyar.appointment.mapper;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.api.dto.MedicalDocumentResponse;
import ir.ArkByte.hamyar.appointment.domain.MedicalDocument;

/** Safe API projection of medical document metadata. */
@Component
public class MedicalDocumentMapper {

    public MedicalDocumentResponse toResponse(MedicalDocument document) {
        return new MedicalDocumentResponse(
                document.getId(),
                document.getAppointment() == null ? null : document.getAppointment().getId(),
                document.getFileName(),
                document.getMimeType(),
                document.getFileSize() == null ? null : document.getFileSize().longValue(),
                document.getUploadedAt());
    }
}

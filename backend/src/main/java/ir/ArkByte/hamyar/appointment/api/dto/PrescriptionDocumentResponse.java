package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Metadata of an uploaded prescription document. Physical storage paths and storage keys are never
 * exposed.
 */
@Schema(description = "Metadata of a prescription document uploaded to a completed appointment. "
        + "No physical storage path or public file URL is exposed.")
public record PrescriptionDocumentResponse(
        @Schema(description = "Prescription document id.", example = "87",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Owning appointment id.", example = "501",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long appointmentId,
        @Schema(description = "Original display file name only; never a path.", example = "prescription.pdf",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String fileName,
        @Schema(description = "Validated media type.", example = "application/pdf",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String mimeType,
        @Schema(description = "Validated file size in bytes.", example = "1024",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long fileSize,
        @Schema(description = "Upload time.", example = "2026-12-18T10:00:00Z",
                format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED)
        Instant uploadedAt) {
}
